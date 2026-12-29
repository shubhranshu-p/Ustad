package ustad.lesson;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import ustad.UstadException;
import ustad.ai.LanguageAi;
import ustad.ai.LanguageAi.LineAnswer;
import ustad.ai.LanguageAi.Recording;
import ustad.ai.LanguageAi.Sound;
import ustad.ai.LanguageAi.Spoken;
import ustad.ai.LanguageAi.Transcript;
import ustad.ai.Languages;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Everything that happens to a lesson, from the tutor's upload to the learner's questions. */
@Service
public class LessonService {

    static final double LONGEST_VIDEO = 120;

    private final LanguageAi ai;
    private final VoiceMaker voiceMaker;
    private final MediaStore media;
    private final LessonRepository lessons;
    private final VoiceRepository voices;
    private final QuestionRepository questions;
    private final SuggestionRepository suggestions;

    /** One lock for each voice, so two learners never pay for making the same voice twice. */
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    public LessonService(
            LanguageAi ai,
            VoiceMaker voiceMaker,
            MediaStore media,
            LessonRepository lessons,
            VoiceRepository voices,
            QuestionRepository questions,
            SuggestionRepository suggestions) {
        this.ai = ai;
        this.voiceMaker = voiceMaker;
        this.media = media;
        this.lessons = lessons;
        this.voices = voices;
        this.questions = questions;
        this.suggestions = suggestions;
    }

    public record NewLesson(Lesson lesson, String tutorKey) {}

    /**
     * Saves a video as a new lesson. "sound" is the sound of the same video as a WAV file, which
     * the browser takes out before it uploads.
     */
    public NewLesson create(MultipartFile video, byte[] sound, String language, boolean cloneVoice) {
        if (!language.equals("unknown")) {
            Languages.check(language);
        }
        String type = MediaStore.videoType(video);
        Wav wav = Wav.read(sound);
        if (wav.seconds() > LONGEST_VIDEO + 0.05) {
            throw new UstadException(
                    HttpStatus.CONTENT_TOO_LARGE, "This video is too long. Please choose a shorter clip.");
        }
        if (wav.isSilent()) {
            throw new UstadException(HttpStatus.BAD_REQUEST, "This video has no sound.");
        }
        // Separate the consented and standard audio caches, including transcript timestamps.
        String hash = (cloneVoice ? "clone-" : "") + MediaStore.fingerprint(video);
        Lesson same =
                lessons.findFirstByVideoIdStartingWith(
                                hash + (language.equals("unknown") ? "" : "-" + language))
                        .filter(lesson -> media.hasVideo(lesson.getVideoId()))
                        .orElse(null);
        String shareKey = Keys.shareKey();
        String tutorKey = Keys.tutorKey();
        String owner = Keys.fingerprint(tutorKey);
        Lesson lesson = same == null ? hear(video, wav, language, hash, type, shareKey, owner)
                : new Lesson(
                        shareKey,
                        same.getVideoId(),
                        owner,
                        same.getLanguage(),
                        same.getSeconds(),
                        same.getVideoType(),
                        copy(same.getSentences()));
        lessons.save(lesson);
        return new NewLesson(lesson, tutorKey);
    }

    /** Writes down a video that Ustad has not seen before, and keeps its file. */
    private Lesson hear(
            MultipartFile video,
            Wav wav,
            String language,
            String hash,
            String type,
            String shareKey,
            String owner) {
        Transcript transcript = transcribeVideo(wav, language);
        List<Sentence> sentences = Sentences.from(transcript.words());
        if (sentences.isEmpty()) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Ustad could not hear any words in this video.");
        }
        if (!Languages.NAMES.containsKey(transcript.languageCode())) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST,
                    "Ustad does not know this language yet. Choose the language and try again.");
        }
        String videoId = hash + "-" + transcript.languageCode();
        makeRoomFor(video.getSize());
        media.saveVideo(videoId, video);
        if (videoId.startsWith("clone-")) {
            Wav speech = wav.trimmed();
            media.saveVoice(videoId, "reference", speech.slice(0, Math.min(speech.samples().length, speech.rate()*12)).toFile());
        }
        return new Lesson(
                shareKey,
                videoId,
                owner,
                transcript.languageCode(),
                wav.seconds(),
                type,
                sentences);
    }

    // Keep each speech request below 30 seconds and retain the original video clock.
    private Transcript transcribeVideo(Wav wav, String language) {
        List<Spoken> words = new ArrayList<>();
        for (int start = 0; start < wav.samples().length; ) {
            int end = wav.nextCut(start);
            Wav clip = wav.slice(start, end);
            double offset = (double) start / wav.rate();
            start = end;
            if (clip.isSilent()) continue;
            Transcript part = ai.transcribe(new Recording(clip.toFile(), "audio/wav"), language);
            if (part.words().isEmpty()) continue;
            if (language.equals("unknown")) language = part.languageCode();
            for (Spoken word : part.words()) {
                words.add(new Spoken(word.text(), offset + word.start(), offset + word.end()));
            }
        }
        return new Transcript("", language, words);
    }

    private static List<Sentence> copy(List<Sentence> sentences) {
        return sentences.stream()
                .map(each -> new Sentence(each.getStart(), each.getEnd(), each.getText()))
                .toList();
    }

    /** Deletes the oldest lessons until the new video fits. The demo is not a lesson, so it stays. */
    private synchronized void makeRoomFor(long bytes) {
        while (!media.hasRoomFor(bytes)) {
            Lesson oldest = lessons.findFirstByOrderByCreatedAt().orElse(null);
            if (oldest == null) {
                return;
            }
            remove(oldest);
        }
    }

    public Lesson open(String shareKey) {
        return lessons.findById(Keys.tidy(shareKey))
                .orElseThrow(
                        () ->
                                new UstadException(
                                        HttpStatus.NOT_FOUND, "There is no lesson with this key."));
    }

    public Resource video(Lesson lesson) {
        return media.video(lesson.getVideoId());
    }

    /** Step 1 of a new voice: the words. The language of the video itself needs no new words. */
    public List<Sentence> words(Lesson lesson, String language) {
        Languages.check(language);
        if (language.equals(lesson.getLanguage())) {
            return lesson.getSentences();
        }
        synchronized (lock(lesson, language)) {
            return voice(lesson, language).getSentences();
        }
    }

    /** Step 2: the sound. Returns the sentences again, with the times of the new voice. */
    public List<Sentence> sound(Lesson lesson, String language) {
        Languages.check(language);
        if (language.equals(lesson.getLanguage())) {
            return lesson.getSentences();
        }
        synchronized (lock(lesson, language)) {
            Voice voice = voice(lesson, language);
            if (!media.hasVoice(lesson.getVideoId(), language)) {
                VoiceMaker.Track track =
                        voiceMaker.make(
                                withTimesOf(lesson, voice.getSentences()),
                                lesson.getSeconds(),
                                language, reference(lesson));
                media.saveVoice(lesson.getVideoId(), language, track.sound().toFile());
                voice.setSentences(track.sentences());
                voice = voices.save(voice);
            }
            return voice.getSentences();
        }
    }

    private byte[] reference(Lesson lesson) {
        if (!lesson.usesClone()) return null;
        try {
            return media.voice(lesson.getVideoId(), "reference").getContentAsByteArray();
        } catch (java.io.IOException error) {
            throw new UstadException(HttpStatus.NOT_FOUND,"Upload the lesson again to restore the voice.");
        }
    }

    public Resource soundFile(Lesson lesson, String language) {
        Languages.check(language);
        return media.voice(lesson.getVideoId(), language);
    }

    private Object lock(Lesson lesson, String language) {
        return locks.computeIfAbsent(lesson.getVideoId() + language, key -> new Object());
    }

    private Voice voice(Lesson lesson, String language) {
        return voices.findByVideoIdAndLanguage(lesson.getVideoId(), language)
                .orElseGet(
                        () -> {
                            List<String> texts =
                                    ai.translateForVoice(
                                            lesson.getSentences().stream()
                                                    .map(
                                                            s ->
                                                                    new Spoken(
                                                                            s.getText(),
                                                                            s.getStart(),
                                                                            s.getEnd()))
                                                    .toList(),
                                            lesson.getLanguage(),
                                            language);
                            List<Sentence> sentences = new ArrayList<>();
                            for (int i = 0; i < texts.size(); i++) {
                                Sentence original = lesson.getSentences().get(i);
                                sentences.add(
                                        new Sentence(
                                                original.getStart(),
                                                original.getEnd(),
                                                texts.get(i)));
                            }
                            return voices.save(
                                    new Voice(lesson.getVideoId(), language, sentences));
                        });
    }

    /** The translated words with the times of the original speaker. */
    private static List<Sentence> withTimesOf(Lesson lesson, List<Sentence> translated) {
        List<Sentence> sentences = new ArrayList<>();
        for (int i = 0; i < translated.size(); i++) {
            Sentence original = lesson.getSentences().get(i);
            sentences.add(
                    new Sentence(
                            original.getStart(), original.getEnd(), translated.get(i).getText()));
        }
        return sentences;
    }

    public Question ask(Lesson lesson, String text, String language) {
        Languages.check(language);
        String asked = text == null ? "" : text.strip();
        if (asked.isEmpty() || asked.length() > 300) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Write a question of up to 300 letters.");
        }
        String key = lesson.getShareKey();
        List<Sentence> original = lesson.getSentences();
        List<String> lines = new ArrayList<>(lines(lesson, language));
        // Answers that the tutor gave before are part of the lesson too.
        List<Question> tutorAnswers =
                questions.findByShareKeyAndFlaggedTrueOrderByAskedAt(key).stream()
                        .filter(earlier -> !earlier.getTutorAnswer().isEmpty())
                        .toList();
        for (Question earlier : tutorAnswers) {
            lines.add(
                    "Question: " + earlier.getQuestion() + " Answer: " + earlier.getTutorAnswer());
        }

        LineAnswer found = ai.answerFromLines(lines, asked, language);
        if (found.line() == 0) {
            // The AI sometimes misses an answer, so it looks once more.
            found = ai.answerFromLines(lines, asked, language);
        }
        Question question = new Question(key, language, asked);
        if (found.line() > original.size()) {
            String tutorAnswer =
                    tutorAnswers.get(found.line() - 1 - original.size()).getTutorAnswer();
            question.answeredByTutor(tutorAnswer, found.text());
        } else if (found.line() > 0) {
            question.answeredByVideo(found.text(), original.get(found.line() - 1));
        } else {
            // A sample question always has an answer, because we saved it with the question.
            suggestions
                    .findByVideoIdAndLanguageOrderById(lesson.getVideoId(), language)
                    .stream()
                    .filter(sample -> sample.getQuestion().equals(asked))
                    .findFirst()
                    .ifPresent(
                            sample ->
                                    question.answeredByVideo(
                                            sample.getAnswer(),
                                            original.get(sample.getLine() - 1)));
        }
        return questions.save(question);
    }

    /**
     * The sentences of the lesson, together with the same sentences in the learner's language if
     * that voice was made, so that the words of a question match.
     */
    private List<String> lines(Lesson lesson, String language) {
        List<String> original = lesson.getSentences().stream().map(Sentence::getText).toList();
        return voices.findByVideoIdAndLanguage(lesson.getVideoId(), language)
                .map(Voice::getSentences)
                .map(
                        own -> {
                            List<String> both = new ArrayList<>();
                            for (int i = 0; i < original.size(); i++) {
                                both.add(original.get(i) + " / " + own.get(i).getText());
                            }
                            return both;
                        })
                .orElse(original);
    }

    /** Sample questions about this lesson. They are written once for each language, then saved. */
    public List<Suggestion> suggestions(Lesson lesson, String language) {
        Languages.check(language);
        String videoId = lesson.getVideoId();
        synchronized (lock(lesson, "questions " + language)) {
            List<Suggestion> saved = suggestions.findByVideoIdAndLanguageOrderById(videoId, language);
            if (!saved.isEmpty()) {
                return saved;
            }
            return suggestions.saveAll(
                    ai.suggestQuestions(lines(lesson, language), language).stream()
                            .map(
                                    idea ->
                                            new Suggestion(
                                                    videoId,
                                                    language,
                                                    idea.question(),
                                                    idea.answer(),
                                                    idea.line()))
                            .toList());
        }
    }

    /** The learner chose the tutor for a question that the video does not answer. */
    public Question sendToTutor(Lesson lesson, String id) {
        Question question = question(lesson, id);
        question.sendToTutor();
        return questions.save(question);
    }

    /** The learner chose Sarvam's AI model for a question that the video does not answer. */
    public Question askAi(Lesson lesson, String id) {
        Question question = question(lesson, id);
        if (question.getAnswer().isEmpty()) {
            question.answeredByAi(
                    ai.answerFreely(
                            lesson.getSentences().stream().map(Sentence::getText).toList(),
                            question.getQuestion(),
                            question.getLanguage()));
        }
        return questions.save(question);
    }

    /** Speech to text first, then the same steps as a typed question. */
    public Question askByVoice(Lesson lesson, Recording recording, String language) {
        Languages.check(language);
        String text = ai.transcribe(recording, language).text();
        if (text.isBlank()) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Ustad could not hear a question. Please try again.");
        }
        return ask(lesson, text.length() > 300 ? text.substring(0, 300) : text, language);
    }

    public byte[] speak(String text, String language) {
        return ai.speak(text, language, 1, Sound.MP3);
    }

    /** A learner looks here whether the tutor has answered in the meantime. */
    public Question question(Lesson lesson, String id) {
        return questions.findByIdAndShareKey(id, lesson.getShareKey())
                .orElseThrow(
                        () -> new UstadException(HttpStatus.NOT_FOUND, "No such question."));
    }

    // ---------- Only for the tutor ----------

    public List<Question> forTutor(Lesson lesson, String tutorKey) {
        checkTutor(lesson, tutorKey);
        return questions.findByShareKeyAndFlaggedTrueOrderByAskedAt(lesson.getShareKey());
    }

    /** The question in the language of the video, so that the tutor can read it. */
    public String inTutorLanguage(Lesson lesson, String tutorKey, String id) {
        checkTutor(lesson, tutorKey);
        Question question = question(lesson, id);
        return question.getLanguage().equals(lesson.getLanguage())
                ? question.getQuestion()
                : ai.translate(
                        question.getQuestion(), question.getLanguage(), lesson.getLanguage());
    }

    public Question answer(Lesson lesson, String tutorKey, String id, String text) {
        checkTutor(lesson, tutorKey);
        String answer = text == null ? "" : text.strip();
        if (answer.isEmpty() || answer.length() > 500) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Write an answer of up to 500 letters.");
        }
        Question question = question(lesson, id);
        String translated =
                question.getLanguage().equals(lesson.getLanguage())
                        ? answer
                        : ai.translate(answer, lesson.getLanguage(), question.getLanguage());
        question.answeredByTutor(answer, translated);
        return questions.save(question);
    }

    public void delete(Lesson lesson, String tutorKey) {
        checkTutor(lesson, tutorKey);
        remove(lesson);
    }

    private void remove(Lesson lesson) {
        questions.deleteAll(questions.findByShareKey(lesson.getShareKey()));
        lessons.delete(lesson);
        String videoId = lesson.getVideoId();
        if (!lessons.existsByVideoId(videoId)) { // no other lesson uses this video
            voices.deleteAll(voices.findByVideoId(videoId));
            suggestions.deleteAll(suggestions.findByVideoId(videoId));
            media.delete(videoId);
        }
    }

    private static void checkTutor(Lesson lesson, String tutorKey) {
        if (!Keys.matches(tutorKey, lesson.getTutorKeyHash())) {
            throw new UstadException(HttpStatus.FORBIDDEN, "Only the tutor can do this.");
        }
    }
}
