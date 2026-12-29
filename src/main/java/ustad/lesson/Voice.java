package ustad.lesson;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.ArrayList;
import java.util.List;

/** One video in one other language. It is made once and then used again, to save credits. */
@Entity
@Table(
        name = "voices",
        uniqueConstraints = @UniqueConstraint(columnNames = {"videoId", "language"}))
public class Voice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String videoId;

    @Column(nullable = false, length = 10)
    private String language;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "voice_sentences", joinColumns = @JoinColumn(name = "voice_id"))
    @OrderColumn(name = "position")
    private List<Sentence> sentences = new ArrayList<>();

    protected Voice() {}

    public Voice(String videoId, String language, List<Sentence> sentences) {
        this.videoId = videoId;
        this.language = language;
        this.sentences.addAll(sentences);
    }

    public List<Sentence> getSentences() {
        return sentences;
    }

    /** The new voice can start a sentence a little later than the speaker did. */
    public void setSentences(List<Sentence> sentences) {
        this.sentences.clear();
        this.sentences.addAll(sentences);
    }
}
