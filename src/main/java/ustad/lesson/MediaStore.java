package ustad.lesson;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ustad.UstadException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Keeps the videos and voices as files. Each video has a folder with its id as the name. */
@Component
public class MediaStore {

    private static final long MB = 1024 * 1024;

    private final Path root;
    private final long limit;

    public MediaStore(
            @Value("${ustad.data-dir}") String folder,
            @Value("${ustad.data-limit-mb}") long limitMb) {
        this.root = Path.of(folder).toAbsolutePath();
        this.limit = limitMb * MB;
    }

    /** Is there room for this many more bytes? All lessons together may not fill the disk. */
    boolean hasRoomFor(long bytes) {
        if (!Files.isDirectory(root)) {
            return true;
        }
        try (var files = Files.walk(root)) {
            long used = files.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum();
            return used + bytes <= limit;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Looks at the first bytes, because a file name or type can say anything. */
    static String videoType(MultipartFile video) {
        try (InputStream input = video.getInputStream()) {
            byte[] start = input.readNBytes(12);
            String text = new String(start, StandardCharsets.ISO_8859_1);
            if (text.startsWith("ftyp", 4)) {
                return "video/mp4"; // MP4, and the MOV files that iPhones record
            }
            if (text.startsWith("\u001aE\u00df\u00a3")) {
                return "video/webm";
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        throw new UstadException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Choose an MP4, MOV or WebM video.");
    }

    /** The same file always gives the same fingerprint. */
    static String fingerprint(MultipartFile video) {
        try (InputStream input = video.getInputStream()) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] part = new byte[65536];
            for (int read = input.read(part); read > 0; read = input.read(part)) {
                digest.update(part, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has SHA-256
        }
    }

    boolean hasVideo(String videoId) {
        return Files.isReadable(root.resolve(videoId).resolve("video"));
    }

    void saveVideo(String videoId, MultipartFile video) {
        try {
            Files.createDirectories(root.resolve(videoId));
            video.transferTo(root.resolve(videoId).resolve("video"));
        } catch (IOException e) {
            delete(videoId);
            throw full();
        }
    }

    Resource video(String videoId) {
        return readable(root.resolve(videoId).resolve("video"));
    }

    void saveVoice(String videoId, String language, byte[] sound) {
        try {
            Files.write(voiceFile(videoId, language), sound);
        } catch (IOException e) {
            throw full();
        }
    }

    boolean hasVoice(String videoId, String language) {
        return Files.isReadable(voiceFile(videoId, language));
    }

    Resource voice(String videoId, String language) {
        return readable(voiceFile(videoId, language));
    }

    void delete(String videoId) {
        Path folder = root.resolve(videoId);
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (var files = Files.list(folder)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
            Files.delete(folder);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path voiceFile(String videoId, String language) {
        return root.resolve(videoId).resolve(language + ".wav");
    }

    private static UstadException full() {
        return new UstadException(
                HttpStatus.INSUFFICIENT_STORAGE,
                "Ustad has no room for this file right now. Please try again later.");
    }

    private static Resource readable(Path file) {
        if (!Files.isReadable(file)) {
            throw new UstadException(HttpStatus.NOT_FOUND, "This file is no longer here.");
        }
        return new FileSystemResource(file);
    }
}
