package ustad.lesson;

import ustad.ai.LanguageAi.Spoken;

import java.util.ArrayList;
import java.util.List;

/** Turns single words with their times into sentences. */
final class Sentences {

    private static final double LONG_PAUSE = 0.9;
    private static final double LONGEST = 9;

    private Sentences() {}

    static List<Sentence> from(List<Spoken> words) {
        List<Sentence> sentences = new ArrayList<>();
        List<Spoken> current = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            current.add(words.get(i));
            boolean last = i == words.size() - 1;
            if (last || endsHere(current, words.get(i + 1))) {
                sentences.add(join(current));
                current.clear();
            }
        }
        return sentences;
    }

    /** A sentence ends at a full stop, at a long pause, or when it gets too long to follow. */
    private static boolean endsHere(List<Spoken> current, Spoken next) {
        Spoken word = current.get(current.size() - 1);
        double length = word.end() - current.get(0).start();
        return word.text().matches(".*[.!?।॥]")
                || next.start() - word.end() > LONG_PAUSE
                || length > LONGEST
                || length > LONGEST / 2 && word.text().endsWith(",");
    }

    private static Sentence join(List<Spoken> words) {
        String text = String.join(" ", words.stream().map(Spoken::text).toList());
        return new Sentence(words.get(0).start(), words.get(words.size() - 1).end(), text);
    }
}
