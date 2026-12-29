package ustad.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import ustad.UstadException;
import ustad.ai.LanguageAi;
import ustad.ai.Languages;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Answers questions about the videos on the first page. An answer must come from what the speaker
 * said. Anything else comes back with covered = false, and the page flags it for the creator.
 */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private final LanguageAi ai;
    private final Map<String, Video> videos;

    public DemoController(LanguageAi ai, JsonMapper json) throws IOException {
        this.ai = ai;
        // To add a video, put its files in static/demo and add its name here.
        this.videos = Map.of("chicken", read(json, "chicken"));
    }

    @PostMapping("/{name}/questions")
    public Reply ask(@PathVariable String name, @RequestBody AskRequest request) {
        Video video = videos.get(name);
        if (video == null) {
            throw new UstadException(HttpStatus.NOT_FOUND, "There is no such video.");
        }
        String question = request.question() == null ? "" : request.question().strip();
        if (question.isEmpty() || question.length() > 300) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Write a question of up to 300 letters.");
        }

        Languages.check(request.language());

        // Each sentence in English and in the viewer's language, so that words like ghee and तूप match.
        List<String> lines =
                video.lines().stream()
                        .map(line -> line.in("en-IN") + " / " + line.in(request.language()))
                        .toList();
        // What Sarvam answered to the suggested questions before. It helps when there are no credits
        // or no connection, and when the AI misses an answer that is in the video.
        LanguageAi.LineAnswer saved = video.saved().get(request.language() + question);
        LanguageAi.LineAnswer answer;
        try {
            answer = ai.answerFromLines(lines, question, request.language());
            if (answer.line() == 0) {
                // The AI sometimes misses an answer, so it looks once more before we flag it.
                answer = ai.answerFromLines(lines, question, request.language());
            }
            if (answer.line() == 0 && saved != null) {
                answer = saved;
            }
        } catch (UstadException problem) {
            if (saved == null) {
                throw problem;
            }
            answer = saved;
        }
        if (answer.line() == 0) {
            return new Reply(question, false, "", "", 0, "");
        }
        Line line = video.lines().get(answer.line() - 1);
        return new Reply(
                question, true, answer.text(), line.quote(), line.start(), "");
    }

    /** Speech to text first, then the same steps as a typed question. The answer is also spoken. */
    @PostMapping("/{name}/questions/voice")
    public Reply askByVoice(
            @PathVariable String name,
            @RequestParam MultipartFile clip,
            @RequestParam String language) {
        Languages.check(language);
        String question = ai.transcribe(Uploads.recording(clip), language).text();
        if (question.isBlank()) {
            return new Reply("", false, "", "", 0, "");
        }
        Reply reply = ask(name, new AskRequest(question, language));
        if (!reply.covered()) {
            return reply;
        }
        String speech = Base64.getEncoder().encodeToString(ai.speak(reply.answer(), language, 1, LanguageAi.Sound.MP3));
        return new Reply(question, true, reply.answer(), reply.quote(), reply.at(), speech);
    }

    /** The video has no answer, and the visitor wants to ask Sarvam's AI model. */
    @PostMapping("/{name}/questions/ai")
    public Reply askAi(@PathVariable String name, @RequestBody AskRequest request) {
        Video video = videos.get(name);
        if (video == null) {
            throw new UstadException(HttpStatus.NOT_FOUND, "There is no such video.");
        }
        Languages.check(request.language());
        String question = request.question() == null ? "" : request.question().strip();
        if (question.isEmpty() || question.length() > 300) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Write a question of up to 300 letters.");
        }
        // What the speaker says in the original video. The page shows the same lines.
        List<String> lines = video.lines().stream().map(Line::quote).distinct().toList();
        String saved = video.estimates().get(request.language() + question);
        String answer;
        try {
            answer = ai.answerFreely(lines, question, request.language());
        } catch (UstadException problem) {
            if (saved == null) {
                throw problem;
            }
            answer = saved;
        }
        return new Reply(question, true, answer, "", 0, "");
    }

    private static Video read(JsonMapper json, String name) throws IOException {
        try (InputStream file =
                new ClassPathResource("static/demo/" + name + ".json").getInputStream()) {
            JsonNode data = json.readTree(file);
            List<Line> lines = new ArrayList<>();
            String source = data.path("source").asString();
            for (JsonNode line : data.path("lines")) {
                JsonNode text = line.path("text");
                lines.add(
                        new Line(
                                line.path("start").asDouble(),
                                text.path(source).asString(),
                                text));
            }
            // The speaker names the ingredients in several sentences. This extra line lists them
            // together, and points to the sentence that names the first ones.
            JsonNode ingredients = data.path("ingredients");
            Line first = lines.get(ingredients.path("line").asInt());
            lines.add(new Line(first.start(), first.quote(), ingredients.path("text")));
            Map<String, LanguageAi.LineAnswer> saved = new HashMap<>();
            for (JsonNode answer : data.path("saved")) {
                saved.put(
                        answer.path("language").asString() + answer.path("question").asString(),
                        new LanguageAi.LineAnswer(
                                answer.path("answer").asString(), answer.path("line").asInt()));
            }
            Map<String, String> estimates = new HashMap<>();
            for (JsonNode answer : data.path("estimates")) {
                estimates.put(
                        answer.path("language").asString() + answer.path("question").asString(),
                        answer.path("answer").asString());
            }
            return new Video(lines, saved, estimates);
        }
    }

    /** One sentence, the second at which the speaker starts to say it, and the original words. */
    record Line(double start, String quote, JsonNode text) {
        String in(String language) {
            return text.path(language).asString();
        }
    }

    /**
     * "saved" has the answers to the suggested questions, for when Sarvam cannot be reached.
     * "estimates" has what Sarvam AI answered to the one that is not in the video.
     */
    record Video(
            List<Line> lines,
            Map<String, LanguageAi.LineAnswer> saved,
            Map<String, String> estimates) {}

    public record AskRequest(String question, String language) {}

    /** "speech" is the spoken answer as MP3 in base64. It is empty for typed questions. */
    public record Reply(
            String question,
            boolean covered,
            String answer,
            String quote,
            double at,
            String speech) {}
}
