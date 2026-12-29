package ustad.lesson;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A sample question about a video in one language, with the answer from the video. */
@Entity
@Table(name = "suggestions")
public class Suggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String videoId;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(nullable = false, length = 500)
    private String question;

    @Column(nullable = false, length = 1000)
    private String answer;

    /** The sentence that has the answer. It counts from 1. */
    @Column(nullable = false)
    private int line;

    protected Suggestion() {}

    Suggestion(String videoId, String language, String question, String answer, int line) {
        this.videoId = videoId;
        this.language = language;
        this.question = question;
        this.answer = answer;
        this.line = line;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public int getLine() {
        return line;
    }
}
