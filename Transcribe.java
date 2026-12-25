import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

public class Transcribe {
    private static final URI ENDPOINT = URI.create("https://api.sarvam.ai/speech-to-text");

    public static void main(String[] args) {
        try {
            if (args.length != 1) {
                throw new IllegalArgumentException("Usage: java Transcribe.java <short-audio-file>");
            }
            Path clip = Path.of(args[0]);
            if (!Files.isRegularFile(clip) || !Files.isReadable(clip) || Files.size(clip) == 0) {
                throw new IllegalArgumentException("Choose a readable, non-empty audio file.");
            }
            String name = clip.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            String extension = name.substring(name.lastIndexOf('.') + 1);
            String type = switch (extension) {
                case "m4a" -> "audio/mp4";
                case "wav" -> "audio/wav";
                case "mp3" -> "audio/mpeg";
                default -> throw new IllegalArgumentException("Use an M4A, WAV or MP3 recording.");
            };
            String key = System.getenv("SARVAM_API_KEY");
            if ((key == null || key.isBlank()) && System.console() != null) {
                char[] input = System.console().readPassword("Sarvam API key (hidden): ");
                if (input != null) {
                    key = new String(input);
                    java.util.Arrays.fill(input, ' ');
                }
            }
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("Missing key. Run in Terminal or set SARVAM_API_KEY.");
            }
            if (!key.strip().matches("[!-~]+")) {
                throw new IllegalArgumentException("Invalid key format.");
            }
            transcribe(clip, type, extension, key.strip());
        } catch (IOException | IllegalArgumentException e) {
            System.err.println(e instanceof IOException ? "Could not read or send the recording. Check the file and connection." : e.getMessage());
            System.exit(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.exit(130);
        }
    }

    private static String field(String boundary, String name, String value) {
        return "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
                + "\"\r\n\r\n" + value + "\r\n";
    }

    private static void transcribe(Path clip, String type, String extension, String key) throws IOException, InterruptedException {
        String boundary = "Ustad-" + UUID.randomUUID();
        String prefix = field(boundary, "model", "saaras:v4")
                + field(boundary, "mode", "transcribe")
                + field(boundary, "language_code", "unknown")
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"lesson."
                + extension + "\"\r\nContent-Type: " + type + "\r\n\r\n";
        var body = BodyPublishers.concat(BodyPublishers.ofString(prefix), BodyPublishers.ofFile(clip),
                BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
        var request = HttpRequest.newBuilder(ENDPOINT)
                .timeout(Duration.ofSeconds(60))
                .header("api-subscription-key", key)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(body).build();
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            System.err.println("Sarvam returned HTTP " + response.statusCode()
                    + ". Check your key, account access, audio format and clip length.");
            System.exit(1);
        }
        System.out.println(response.body());
    }
}
