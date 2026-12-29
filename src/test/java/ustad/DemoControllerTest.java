package ustad;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import tools.jackson.databind.json.JsonMapper;

import ustad.ai.LanguageAi;
import ustad.ai.LanguageAi.LineAnswer;
import ustad.ai.LanguageAi.Sound;
import ustad.ai.LanguageAi.Transcript;
import ustad.web.DemoController;
import ustad.web.DemoController.AskRequest;

import java.util.List;

/** Checks the first page's questions with a pretend AI. No key, no cost. */
class DemoControllerTest {

    private final LanguageAi ai = mock(LanguageAi.class);
    private DemoController demo;

    @BeforeEach
    void start() throws Exception {
        demo = new DemoController(ai, new JsonMapper());
    }

    @Test
    void anAnswerPointsToTheMomentInTheVideo() {
        when(ai.answerFromLines(anyList(), anyString(), eq("ta-IN")))
                .thenReturn(new LineAnswer("10 ml of ghee.", 4));

        var reply = demo.ask("chicken", new AskRequest("How much ghee?", "ta-IN"));

        assertTrue(reply.covered());
        assertEquals("10 ml of ghee.", reply.answer());
        assertEquals(14.91, reply.at());
        assertTrue(reply.quote().contains("10 एम एल घी"));
    }

    @Test
    void theListOfIngredientsPointsToTheSentenceThatNamesThem() {
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(new LineAnswer("Chicken, salt and ghee.", 7));

        var reply = demo.ask("chicken", new AskRequest("What do I need?", "en-IN"));

        assertEquals(5.59, reply.at());
        assertTrue(reply.quote().contains("पेपर पाउडर"));
    }

    @Test
    void aQuestionTheVideoDoesNotCoverIsFlagged() {
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(LineAnswer.NOT_COVERED);

        assertFalse(demo.ask("chicken", new AskRequest("How much protein?", "ta-IN")).covered());
    }

    @Test
    void suggestedQuestionsStillWorkWithoutCredits() {
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenThrow(new UstadException(HttpStatus.TOO_MANY_REQUESTS, "No credits."));

        var known = demo.ask("chicken", new AskRequest("How much salt?", "en-IN"));

        assertTrue(known.covered());
        assertEquals(10.76, known.at());
        assertThrows(
                UstadException.class, () -> demo.ask("chicken", new AskRequest("Why?", "en-IN")));
    }

    @Test
    void theEstimateOfSarvamAiAlsoWorksWithoutCredits() {
        when(ai.answerFreely(anyList(), anyString(), anyString()))
                .thenThrow(new UstadException(HttpStatus.TOO_MANY_REQUESTS, "No credits."));

        var known = demo.askAi("chicken", new AskRequest("How much protein is in 200 grams of chicken?", "en-IN"));

        assertTrue(known.answer().startsWith("About "));
        assertThrows(
                UstadException.class,
                () -> demo.askAi("chicken", new AskRequest("Why?", "en-IN")));
    }

    @Test
    void theAiLooksTwiceBeforeAQuestionIsFlagged() {
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(LineAnswer.NOT_COVERED, new LineAnswer("Half a spoon.", 2));

        assertEquals(
                "Half a spoon.",
                demo.ask("chicken", new AskRequest("How much chilli?", "en-IN")).answer());
    }

    @Test
    void aSpokenQuestionIsTurnedIntoTextAndGetsASpokenAnswer() {
        when(ai.transcribe(any(), eq("ta-IN"))).thenReturn(new Transcript("நெய் எவ்வளவு?", "ta-IN", List.of()));
        when(ai.answerFromLines(anyList(), eq("நெய் எவ்வளவு?"), eq("ta-IN")))
                .thenReturn(new LineAnswer("10 ml நெய்.", 4));
        when(ai.speak("10 ml நெய்.", "ta-IN", 1, Sound.MP3)).thenReturn("MP3".getBytes());

        var reply = demo.askByVoice("chicken", clip(), "ta-IN");

        assertEquals("நெய் எவ்வளவு?", reply.question());
        assertEquals("10 ml நெய்.", reply.answer());
        assertEquals("TVAz", reply.speech());
    }

    @Test
    void silenceIsNotAQuestion() {
        when(ai.transcribe(any(), anyString())).thenReturn(new Transcript("", "ta-IN", List.of()));

        assertEquals("", demo.askByVoice("chicken", clip(), "ta-IN").question());
        verify(ai, never()).answerFromLines(anyList(), anyString(), anyString());
    }

    private static MockMultipartFile clip() {
        return new MockMultipartFile("clip", "question.webm", "audio/webm;codecs=opus", new byte[] {1});
    }

    @Test
    void emptyQuestionsAndUnknownVideosNeverReachTheAi() {
        assertThrows(UstadException.class, () -> demo.ask("chicken", new AskRequest(" ", "ta-IN")));
        assertThrows(UstadException.class, () -> demo.ask("chicken", new AskRequest(null, "ta-IN")));
        assertThrows(UstadException.class, () -> demo.ask("dance", new AskRequest("Why?", "ta-IN")));
        assertThrows(
                UstadException.class, () -> demo.ask("chicken", new AskRequest("Why?", "xx-IN")));
        verifyNoInteractions(ai);
    }
}
