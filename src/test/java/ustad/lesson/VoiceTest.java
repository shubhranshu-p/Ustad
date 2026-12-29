package ustad.lesson;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import ustad.UstadException;
import ustad.ai.LanguageAi.Spoken;

import java.util.List;

/** Checks how words become sentences, and how sentences become one voice track. */
class VoiceTest {

    private static Wav tone(double seconds) {
        short[] samples = new short[(int) (seconds * 1000)];
        java.util.Arrays.fill(samples, (short) 5000);
        return new Wav(1000, samples);
    }

    @Test
    void aSentenceEndsAtAFullStopOrALongPause() {
        var sentences =
                Sentences.from(
                        List.of(
                                new Spoken("Add", 0, 0.3),
                                new Spoken("salt.", 0.3, 0.8),
                                new Spoken("Wait", 0.9, 1.2),
                                new Spoken("Stir", 3.0, 3.4),
                                new Spoken("it", 3.4, 3.6)));

        assertEquals(
                List.of("Add salt.", "Wait", "Stir it"),
                sentences.stream().map(Sentence::getText).toList());
        assertEquals(3.0, sentences.get(2).getStart());
        assertEquals(3.6, sentences.get(2).getEnd());
    }

    @Test
    void aLongSentenceMakesTheNextOneWait() {
        var sentences = List.of(new Sentence(0, 1, "one"), new Sentence(1, 2, "two"));

        var track = VoiceMaker.mix(sentences, List.of(tone(1.5), tone(0.5)), 3);

        assertEquals(1.58, track.sentences().get(1).getStart(), 0.001);
        assertEquals(3, track.sound().seconds(), 0.01);
        assertEquals(5000, track.sound().samples()[1400]); // still the first sentence
        assertEquals(0, track.sound().samples()[1540]); // the short gap between them
        assertEquals(5000, track.sound().samples()[1700]); // the second one
    }

    @Test
    void aWavFileCanBeWrittenAndReadAgain() {
        Wav sound = new Wav(16000, new short[] {0, 900, -900, 32000});

        Wav again = Wav.read(sound.toFile());

        assertEquals(16000, again.rate());
        assertArrayEquals(sound.samples(), again.samples());
        assertThrows(UstadException.class, () -> Wav.read("not a sound".getBytes()));
        assertThrows(UstadException.class, () -> Wav.read(new byte[60]));
    }

    @Test
    void findsAndCutsSilence() {
        assertTrue(new Wav(1000, new short[1000]).isSilent());
        Wav padded = new Wav(1000, new short[3000]);
        padded.add(tone(1), 1);
        assertEquals(1, padded.trimmed().seconds(), 0.05);
    }
}
