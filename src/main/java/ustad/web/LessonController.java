package ustad.web;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ustad.lesson.Lesson;
import ustad.lesson.LessonService;
import ustad.lesson.Question;
import ustad.lesson.Sentence;
import ustad.lesson.Suggestion;

import java.io.IOException;
import java.util.Base64;
import java.util.List;

/**
 * The REST API of the "Try it yourself" page. {key} is the share key of a lesson. What only the
 * tutor may do also needs the tutor key, in the X-Tutor-Key header.
 */
@RestController
@RequestMapping("/api/lessons")
public class LessonController {

    private final LessonService service;

    public LessonController(LessonService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Created create(
            @RequestParam MultipartFile video,
            @RequestParam MultipartFile sound,
            @RequestParam(defaultValue = "unknown") String language,
            @RequestParam(defaultValue = "false") boolean cloneVoice,
            @RequestParam(defaultValue = "false") boolean voiceConsent)
            throws IOException {
        if (cloneVoice && !voiceConsent) throw new ustad.UstadException(HttpStatus.BAD_REQUEST,"Confirm voice permission first.");
        LessonService.NewLesson created = service.create(video, sound.getBytes(), language, cloneVoice);
        return new Created(created.tutorKey(), LessonView.of(created.lesson()));
    }

    @GetMapping("/{key}")
    public LessonView open(@PathVariable String key) {
        return LessonView.of(service.open(key));
    }

    @GetMapping("/{key}/video")
    public ResponseEntity<Resource> video(@PathVariable String key) {
        Lesson lesson = service.open(key);
        return file(service.video(lesson), lesson.getVideoType());
    }

    // ---------- Another language, in two steps so that the page can show the real progress ----------

    @PostMapping("/{key}/voices/{language}/words")
    public List<Line> words(@PathVariable String key, @PathVariable String language) {
        return Line.of(service.words(service.open(key), language));
    }

    @PostMapping("/{key}/voices/{language}/sound")
    public List<Line> makeSound(@PathVariable String key, @PathVariable String language) {
        return Line.of(service.sound(service.open(key), language));
    }

    @GetMapping("/{key}/voices/{language}/sound")
    public ResponseEntity<Resource> sound(@PathVariable String key, @PathVariable String language) {
        return file(service.soundFile(service.open(key), language), "audio/wav");
    }

    // ---------- Questions ----------

    /** Sample questions about the terms and steps in the video. */
    @PostMapping("/{key}/suggestions/{language}")
    public List<String> suggestions(@PathVariable String key, @PathVariable String language) {
        return service.suggestions(service.open(key), language).stream()
                .map(Suggestion::getQuestion)
                .toList();
    }

    /** The video has no answer, and the learner wants to ask the tutor. */
    @PostMapping("/{key}/questions/{id}/tutor")
    public Reply askTutor(@PathVariable String key, @PathVariable String id) {
        return Reply.of(service.sendToTutor(service.open(key), id), "");
    }

    /** The video has no answer, and the learner wants to ask Sarvam's AI model. */
    @PostMapping("/{key}/questions/{id}/ai")
    public Reply askAi(@PathVariable String key, @PathVariable String id) {
        return Reply.of(service.askAi(service.open(key), id), "");
    }

    @PostMapping("/{key}/questions")
    public Reply ask(@PathVariable String key, @RequestBody AskRequest request) {
        return Reply.of(service.ask(service.open(key), request.question(), request.language()), "");
    }

    @PostMapping("/{key}/questions/voice")
    public Reply askByVoice(
            @PathVariable String key,
            @RequestParam MultipartFile clip,
            @RequestParam String language) {
        Question question =
                service.askByVoice(service.open(key), Uploads.recording(clip), language);
        if (question.getAnswer().isEmpty()) {
            return Reply.of(question, "");
        }
        byte[] speech = service.speak(question.getAnswer(), language);
        return Reply.of(question, Base64.getEncoder().encodeToString(speech));
    }

    @PostMapping(value="/{key}/questions/{id}/listen", produces="audio/mpeg")
    public byte[] listen(@PathVariable String key, @PathVariable String id) {
        Question question=service.question(service.open(key),id);
        if (question.getAnswer().isBlank()) throw new ustad.UstadException(HttpStatus.BAD_REQUEST,"No answer yet.");
        return service.speak(question.getAnswer(),question.getLanguage());
    }

    @GetMapping("/{key}/questions/{id}")
    public Reply question(@PathVariable String key, @PathVariable String id) {
        return Reply.of(service.question(service.open(key), id), "");
    }

    // ---------- Only for the tutor ----------

    @GetMapping("/{key}/flagged")
    public List<Flagged> flagged(
            @PathVariable String key, @RequestHeader("X-Tutor-Key") String tutorKey) {
        return service.forTutor(service.open(key), tutorKey).stream().map(Flagged::of).toList();
    }

    @PostMapping("/{key}/questions/{id}/translation")
    public Text translation(
            @PathVariable String key,
            @PathVariable String id,
            @RequestHeader("X-Tutor-Key") String tutorKey) {
        Lesson lesson = service.open(key);
        return new Text(service.inTutorLanguage(lesson, tutorKey, id));
    }

    @PostMapping("/{key}/questions/{id}/answer")
    public Flagged answer(
            @PathVariable String key,
            @PathVariable String id,
            @RequestHeader("X-Tutor-Key") String tutorKey,
            @RequestBody Text answer) {
        return Flagged.of(service.answer(service.open(key), tutorKey, id, answer.text()));
    }

    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String key, @RequestHeader("X-Tutor-Key") String tutorKey) {
        service.delete(service.open(key), tutorKey);
    }

    /** Spring sends only the part of the file that the player asks for, so moving the slider works. */
    private static ResponseEntity<Resource> file(Resource file, String type) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).body(file);
    }

    // ---------- What the page sends and gets, as JSON ----------

    public record Created(String tutorKey, LessonView lesson) {}

    public record LessonView(String key, String language, double seconds, boolean cloned, List<Line> lines) {
        static LessonView of(Lesson lesson) {
            return new LessonView(
                    lesson.getShareKey(),
                    lesson.getLanguage(),
                    lesson.getSeconds(), lesson.usesClone(),
                    Line.of(lesson.getSentences()));
        }
    }

    public record Line(double start, String text) {
        static List<Line> of(List<Sentence> sentences) {
            return sentences.stream().map(s -> new Line(s.getStart(), s.getText())).toList();
        }
    }

    public record AskRequest(String question, String language) {}

    /**
     * "covered" is false until there is an answer. "waiting" is true while the tutor has it.
     * "speech" is MP3 in base64, for spoken questions.
     */
    public record Reply(
            String id,
            String question,
            boolean covered,
            boolean byTutor,
            boolean byAi,
            boolean waiting,
            String answer,
            String quote,
            double at,
            String speech) {
        static Reply of(Question question, String speech) {
            return new Reply(
                    question.getId(),
                    question.getQuestion(),
                    !question.getAnswer().isEmpty(),
                    !question.getTutorAnswer().isEmpty(),
                    question.isByAi(),
                    question.isWaitingForTutor(),
                    question.getAnswer(),
                    question.getQuote(),
                    question.getAt(),
                    speech);
        }
    }

    public record Flagged(String id, String question, String language, String answer) {
        static Flagged of(Question question) {
            return new Flagged(
                    question.getId(),
                    question.getQuestion(),
                    question.getLanguage(),
                    question.getTutorAnswer());
        }
    }

    public record Text(String text) {}
}
