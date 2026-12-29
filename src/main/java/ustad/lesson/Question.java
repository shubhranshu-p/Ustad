package ustad.lesson;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A learner's question. If the video has no answer, the learner chooses who answers: the tutor, or
 * Sarvam's AI model from what it knows.
 */
@Entity
@Table(name = "questions")
public class Question {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(nullable = false, length = 20)
    private String shareKey;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(nullable = false, length = 500)
    private String question;

    /** Empty while the question waits for the tutor. */
    @Column(nullable = false, length = 2000)
    private String answer = "";

    /** The answer as the tutor wrote it, in the language of the video. */
    @Column(nullable = false, length = 1000)
    private String tutorAnswer = "";

    /** True when the learner sent it to the tutor, also after the tutor answered. */
    @Column(nullable = false)
    private boolean flagged;

    /** True when the answer comes from the AI model and not from the video. */
    @Column(nullable = false)
    private boolean byAi;

    /** The second of the video that has the answer. */
    @Column(name = "at_second")
    private double at;

    @Column(nullable = false, length = 2000)
    private String quote = "";

    @Column(nullable = false)
    private Instant askedAt = Instant.now();

    protected Question() {}

    public Question(String shareKey, String language, String question) {
        this.shareKey = shareKey;
        this.language = language;
        this.question = question;
    }

    void answeredByVideo(String answer, Sentence sentence) {
        this.answer = answer;
        this.at = sentence.getStart();
        this.quote = sentence.getText();
    }

    void sendToTutor() {
        this.flagged = true;
    }

    void answeredByAi(String answer) {
        this.answer = answer;
        this.byAi = true;
    }

    void answeredByTutor(String tutorAnswer, String translated) {
        this.tutorAnswer = tutorAnswer;
        this.answer = translated;
        this.byAi = false;
    }

    public String getId() {
        return id;
    }

    public String getShareKey() {
        return shareKey;
    }

    public String getLanguage() {
        return language;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public String getTutorAnswer() {
        return tutorAnswer;
    }

    public boolean isFlagged() {
        return flagged;
    }

    public boolean isByAi() {
        return byAi;
    }

    public boolean isWaitingForTutor() {
        return flagged && tutorAnswer.isEmpty();
    }

    public double getAt() {
        return at;
    }

    public String getQuote() {
        return quote;
    }
}
