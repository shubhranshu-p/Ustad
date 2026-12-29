package ustad.ai;

import java.util.List;

/** The language jobs Ustad needs done. SarvamAi does them. Tests use a pretend one. */
public interface LanguageAi {

    /** Speech to text, with the time of every word. "unknown" lets the AI find the language. */
    Transcript transcribe(Recording recording, String languageCode);

    /** Translates the sentences of a video, short enough to say in the time the speaker took. */
    List<String> translateForVoice(List<Spoken> sentences, String from, String to);

    String translate(String text, String from, String to);

    /** Text to speech. A pace of 1 is normal speed. Returns a WAV or MP3 file. */
    byte[] cloneSpeech(String text, String languageCode, byte[] reference);

    byte[] speak(String text, String languageCode, double pace, Sound sound);

    /** Answers a question about a video from its sentences, and says which one has the answer. */
    LineAnswer answerFromLines(List<String> lines, String question, String languageCode);

    /** Writes a few good questions about a video, each with its answer. */
    List<Idea> suggestQuestions(List<String> lines, String languageCode);

    /** Answers from what the AI model knows. It cannot look things up on the web. */
    String answerFreely(List<String> lines, String question, String languageCode);

    enum Sound {
        WAV,
        MP3
    }

    /** A question that the video answers. "line" counts from 1. */
    record Idea(String question, String answer, int line) {}

    record Recording(byte[] audio, String type) {}

    /** One word or one sentence, and when it is said, in seconds. */
    record Spoken(String text, double start, double end) {}

    record Transcript(String text, String languageCode, List<Spoken> words) {}

    /** "line" counts from 1. It is 0 when no sentence answers the question. */
    record LineAnswer(String text, int line) {
        public static final LineAnswer NOT_COVERED = new LineAnswer("", 0);
    }
}
