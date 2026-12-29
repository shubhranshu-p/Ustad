package ustad.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import ustad.UstadException;
import ustad.ai.LanguageAi.Recording;

import java.io.IOException;

/** Checks an uploaded sound and turns it into a Recording. */
final class Uploads {

    private Uploads() {}

    static Recording recording(MultipartFile file) {
        if (file.getSize() > 10485760)
            throw new UstadException(HttpStatus.CONTENT_TOO_LARGE, "Use a shorter audio segment.");
        if (file.isEmpty()) {
            throw new UstadException(HttpStatus.BAD_REQUEST, "The recording is empty.");
        }
        try {
            return new Recording(file.getBytes(), audioType(file.getContentType()));
        } catch (IOException e) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "The recording could not be read. Please try again.");
        }
    }

    /**
     * Browsers use different names for the same kind of sound, such as "audio/webm;codecs=opus".
     */
    private static String audioType(String type) {
        return switch (type == null ? "" : type.split(";")[0].strip().toLowerCase()) {
            case "audio/mp4", "audio/x-m4a", "audio/m4a" -> "audio/mp4";
            case "audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave" -> "audio/wav";
            case "audio/mpeg", "audio/mp3" -> "audio/mpeg";
            case "audio/webm", "video/webm" -> "audio/webm";
            default ->
                    throw new UstadException(
                            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                            "Use an M4A, WAV, MP3 or WebM recording.");
        };
    }
}
