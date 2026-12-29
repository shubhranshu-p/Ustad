package ustad.lesson;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A video that a tutor uploaded, and the sentences in it. */
@Entity
@Table(name = "lessons")
public class Lesson {

    /** The key that the tutor shares. Whoever has it can open the lesson. */
    @Id
    @Column(length = 20)
    private String shareKey;

    /**
     * The fingerprint of the video and its language. Lessons with the same video share its files,
     * voices and sample questions, so Ustad pays for them only once.
     */
    @Column(nullable = false, length = 80)
    private String videoId;

    /** Proves who the tutor is. We keep only its fingerprint, like a password. */
    @Column(nullable = false, length = 64)
    private String tutorKeyHash;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(nullable = false)
    private double seconds;

    @Column(nullable = false, length = 40)
    private String videoType;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "lesson_sentences", joinColumns = @JoinColumn(name = "share_key"))
    @OrderColumn(name = "position")
    private List<Sentence> sentences = new ArrayList<>();

    protected Lesson() {}

    public Lesson(
            String shareKey,
            String videoId,
            String tutorKeyHash,
            String language,
            double seconds,
            String videoType,
            List<Sentence> sentences) {
        this.shareKey = shareKey;
        this.videoId = videoId;
        this.tutorKeyHash = tutorKeyHash;
        this.language = language;
        this.seconds = seconds;
        this.videoType = videoType;
        this.sentences.addAll(sentences);
    }

    public String getShareKey() {
        return shareKey;
    }

    public boolean usesClone() { return videoId.startsWith("clone-"); }

    public String getVideoId() {
        return videoId;
    }

    public String getTutorKeyHash() {
        return tutorKeyHash;
    }

    public String getLanguage() {
        return language;
    }

    public double getSeconds() {
        return seconds;
    }

    public String getVideoType() {
        return videoType;
    }

    public List<Sentence> getSentences() {
        return sentences;
    }
}
