package ustad.lesson;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** One sentence of a lesson, and when it is said, in seconds from the start of the video. */
@Embeddable
public class Sentence {

    // "start" and "end" have a meaning of their own in some databases, so the columns say more.
    @Column(name = "start_second", nullable = false)
    private double start;

    @Column(name = "end_second", nullable = false)
    private double end;

    @Column(name = "words", nullable = false, length = 2000)
    private String text;

    protected Sentence() {}

    public Sentence(double start, double end, String text) {
        this.start = start;
        this.end = end;
        this.text = text;
    }

    public double getStart() {
        return start;
    }

    public double getEnd() {
        return end;
    }

    public String getText() {
        return text;
    }
}
