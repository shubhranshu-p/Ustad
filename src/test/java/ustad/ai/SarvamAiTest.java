package ustad.ai;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import ustad.UstadException;
import ustad.ai.LanguageAi.Recording;
import ustad.ai.LanguageAi.Sound;
import ustad.ai.LanguageAi.Spoken;
import ustad.ai.LanguageAi.Transcript;

import java.util.List;

/**
 * Checks what we send to Sarvam and how we read replies, using a pretend Sarvam. No key, no cost.
 */
class SarvamAiTest {

    private MockRestServiceServer sarvam;
    private SarvamAi ai;

    @BeforeEach
    void start() {
        RestClient.Builder builder = RestClient.builder();
        sarvam = MockRestServiceServer.bindTo(builder).build();
        ai = new SarvamAi(builder, "http://sarvam", "test-key", new Budget(10));
    }

    @Test
    void sendsTheRecordingAndReadsTheWordsWithTheirTimes() {
        sarvam.expect(requestTo("http://sarvam/speech-to-text"))
                .andExpect(header("api-subscription-key", "test-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(content().string(containsString("saaras:v4")))
                .andExpect(content().string(containsString("filename=\"speech.webm\"")))
                .andRespond(
                        withSuccess(
                                "{\"transcript\":\"टायर खोलो\",\"language_code\":\"hi-IN\",\"words\":["
                                        + "{\"text\":\"टायर\",\"start\":0.2,\"end\":0.6},"
                                        + "{\"text\":\"खोलो\",\"start\":null,\"end\":null}]}",
                                MediaType.APPLICATION_JSON));

        assertEquals(
                new Transcript(
                        "टायर खोलो",
                        "hi-IN",
                        List.of(new Spoken("टायर", 0.2, 0.6), new Spoken("खोलो", 0.6, 0.6))),
                ai.transcribe(new Recording("sound".getBytes(), "audio/webm"), "unknown"));
    }

    @Test
    void translatesEverySentence() {
        chatReplies("{\\\"lines\\\":[\\\"Open it\\\",\\\"Wait\\\"]}");
        assertEquals(
                List.of("Open it", "Wait"),
                ai.translateForVoice(
                        List.of(new Spoken("खोलो", 0, 1), new Spoken("रुको", 1, 2)),
                        "hi-IN",
                        "en-IN"));
    }

    @Test
    void sampleQuestionsAskAboutTechnicalWordsOnly() {
        chatReplies(
                "{\\\"terms\\\":[{\\\"term\\\":\\\"server\\\",\\\"everyday\\\":false,\\\"question\\\":\\\"What does it get?\\\",\\\"line\\\":2,\\\"answer\\\":\\\"It gets a request.\\\"},{\\\"term\\\":\\\"chicken\\\",\\\"everyday\\\":true,\\\"question\\\":\\\"What is chicken?\\\",\\\"line\\\":1,\\\"answer\\\":\\\"Food.\\\"}],\\\"steps\\\":[{\\\"question\\\":\\\"How long?\\\",\\\"line\\\":9,\\\"answer\\\":\\\"No such line.\\\"}]}");
        assertEquals(
                List.of(new LanguageAi.Idea("What does server mean?", "It gets a request.", 2)),
                ai.suggestQuestions(List.of("Look here", "The server gets a request"), "en-IN"));
    }

    @Test
    void waitsAndTriesAgainWhenSarvamIsBusy() {
        sarvam.expect(requestTo("http://sarvam/translate"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        sarvam.expect(requestTo("http://sarvam/translate"))
                .andRespond(
                        withSuccess("{\"translated_text\":\"Hi\"}", MediaType.APPLICATION_JSON));
        assertEquals("Hi", ai.translate("नमस्ते", "hi-IN", "en-IN"));
    }

    @Test
    void readsWhichLineAnswersAQuestionAboutAVideo() {
        chatReplies("{\\\"stated\\\":true,\\\"line\\\":2,\\\"answer\\\":\\\"Two minutes.\\\"}");
        var answer = ai.answerFromLines(List.of("Add salt", "Wait 2 minutes"), "How long?", "en-IN");
        assertEquals(2, answer.line());
        assertEquals("Two minutes.", answer.text());
    }

    @Test
    void translatesAnAnswerThatCameBackInEnglish() {
        chatReplies("{\\\"stated\\\":true,\\\"line\\\":1,\\\"answer\\\":\\\"Add salt.\\\"}");
        sarvam.expect(requestTo("http://sarvam/translate"))
                .andExpect(jsonPath("$.target_language_code").value("hi-IN"))
                .andRespond(
                        withSuccess(
                                "{\"translated_text\":\"नमक डालें।\"}",
                                MediaType.APPLICATION_JSON));
        assertEquals(
                "नमक डालें।", ai.answerFromLines(List.of("Add salt"), "क्या?", "hi-IN").text());
    }

    @Test
    void aLineThatDoesNotExistMeansNotCovered() {
        chatReplies("{\\\"stated\\\":true,\\\"line\\\":9,\\\"answer\\\":\\\"40 grams.\\\"}");
        assertEquals(0, ai.answerFromLines(List.of("Add salt"), "Protein?", "en-IN").line());
    }

    @Test
    void submitsReferenceAndReadsClonedSpeech() {
        sarvam.expect(requestTo("http://sarvam/voices/clone"))
                .andExpect(content().string(containsString("ref_audio")))
                .andExpect(content().string(containsString("hi-IN")))
                .andRespond(withSuccess("{\"data\":{\"audio_b64\":\"V0FW\"}}",MediaType.APPLICATION_JSON));
        assertArrayEquals("WAV".getBytes(),ai.cloneSpeech("नमस्ते","hi-IN","reference".getBytes()));
    }

    @Test
    void readsTheSoundFromBase64() {
        sarvam.expect(requestTo("http://sarvam/text-to-speech"))
                .andExpect(jsonPath("$.language_code").value("ta-IN"))
                .andRespond(
                        withSuccess(
                                "{\"audios\":[\"TVAz\"]}",
                                MediaType.APPLICATION_JSON)); // "MP3" in base64
        assertArrayEquals("MP3".getBytes(), ai.speak("text", "ta-IN", 1, Sound.MP3));
    }

    @Test
    void explainsProblemsInPlainWords() {
        sarvam.expect(requestTo("http://sarvam/translate"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        var problem = assertThrows(UstadException.class, () -> ai.translate("a", "hi-IN", "en-IN"));
        assertTrue(problem.getMessage().contains("SARVAM_API_KEY"));
        chatReplies("not json");
        assertThrows(
                UstadException.class, () -> ai.answerFromLines(List.of("a"), "b", "en-IN"));
    }

    @Test
    void stopsWhenTheBudgetOfTheDayIsUsed() {
        Budget budget = new Budget(1);
        budget.useOne();
        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                assertThrows(UstadException.class, budget::useOne).status());
    }

    private void chatReplies(String content) {
        sarvam.reset();
        sarvam.expect(requestTo("http://sarvam/v1/chat/completions"))
                .andExpect(jsonPath("$.model").value("sarvam-105b"))
                .andRespond(
                        withSuccess(
                                "{\"choices\":[{\"message\":{\"content\":\"" + content + "\"}}]}",
                                MediaType.APPLICATION_JSON));
    }
}
