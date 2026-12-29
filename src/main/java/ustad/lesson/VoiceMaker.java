package ustad.lesson;

import org.springframework.stereotype.Component;

import ustad.UstadException;
import ustad.ai.LanguageAi;
import ustad.ai.LanguageAi.Sound;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CompletableFuture;

/**
 * Makes one voice track for a whole video. Every sentence starts when the speaker starts it. A
 * sentence that is too long is spoken faster, and if that is not enough, the next one waits.
 */
@Component
public class VoiceMaker {

    private static final double NORMAL_PACE = 1.05;
    private static final double FASTEST = 1.45;
    private static final double GAP = 0.08;

    private final LanguageAi ai;
    // Sentences are spoken at the same time, which is much quicker than one after the other.
    private final ExecutorService workers = Executors.newFixedThreadPool(6);

    public VoiceMaker(LanguageAi ai) {
        this.ai = ai;
    }

    record Track(Wav sound, List<Sentence> sentences) {}

    Track make(List<Sentence> sentences, double seconds, String language, byte[] reference) {
        List<CompletableFuture<Wav>> spoken = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            Sentence sentence = sentences.get(i);
            double until = i + 1 < sentences.size() ? sentences.get(i + 1).getStart() : seconds;
            double room = until - sentence.getStart() - GAP;
            spoken.add(
                    CompletableFuture.supplyAsync(
                            () -> reference == null ? speak(sentence.getText(), language, room)
                                    : Wav.read(ai.cloneSpeech(sentence.getText(), language, reference)).trimmed(), workers));
        }
        List<Wav> voices = new ArrayList<>();
        try {
            spoken.forEach(voice -> voices.add(voice.join()));
        } catch (CompletionException e) {
            throw e.getCause() instanceof UstadException known ? known : e;
        }
        return mix(sentences, voices, seconds);
    }

    private Wav speak(String text, String language, double room) {
        Wav voice = Wav.read(ai.speak(text, language, NORMAL_PACE, Sound.WAV)).trimmed();
        if (voice.seconds() <= room) {
            return voice;
        }
        double pace = Math.min(FASTEST, NORMAL_PACE * voice.seconds() / Math.max(0.5, room));
        pace = Math.round(pace * 100) / 100.0;
        return Wav.read(ai.speak(text, language, pace, Sound.WAV)).trimmed();
    }

    static Track mix(List<Sentence> sentences, List<Wav> voices, double seconds) {
        List<Sentence> placed = new ArrayList<>();
        double free = 0; // the moment when the sentence before it has ended
        for (int i = 0; i < sentences.size(); i++) {
            double start = Math.max(sentences.get(i).getStart(), free);
            double end = start + voices.get(i).seconds();
            placed.add(new Sentence(start, end, sentences.get(i).getText()));
            free = end + GAP;
        }
        int rate = voices.get(0).rate();
        double length = Math.max(seconds, free);
        Wav track = new Wav(rate, new short[(int) (length * rate)]);
        for (int i = 0; i < voices.size(); i++) {
            track.add(voices.get(i), placed.get(i).getStart());
        }
        return new Track(track, placed);
    }
}
