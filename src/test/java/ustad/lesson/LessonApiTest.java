package ustad.lesson;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import ustad.ai.LanguageAi;
import ustad.ai.LanguageAi.Idea;
import ustad.ai.LanguageAi.LineAnswer;
import ustad.ai.LanguageAi.Spoken;
import ustad.ai.LanguageAi.Transcript;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** The whole way from the tutor's upload to the learner's answer, with a pretend AI. */
@SpringBootTest(properties={"JUDGE_USERNAME=test","JUDGE_PASSWORD=only-in-mockmvc"})
@AutoConfigureMockMvc
class LessonApiTest {

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @MockitoBean LanguageAi ai;

    private org.springframework.test.web.servlet.ResultActions authorized(RequestBuilder request) throws Exception {
        return mvc.perform(ctx -> {
            var r=request.buildRequest(ctx);
            r.getSession().setAttribute("judge",true);
            r.addHeader("X-Ustad","1");
            return r;
        });
    }

    @Test
    void judgesOnly() throws Exception {
        mvc.perform(get("/api/lessons/demo")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/demo/chicken/questions").header("X-Ustad","1")).andExpect(status().isUnauthorized());
        var session=(org.springframework.mock.web.MockHttpSession)mvc.perform(post("/api/session").header("X-Ustad","1")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(java.util.Map.of("username","test","password","only-in-mockmvc"))))
            .andExpect(status().isOk()).andReturn().getRequest().getSession();
        mvc.perform(get("/api/session").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/lessons").session(session)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/session").session(session).header("X-Ustad","1")).andExpect(status().isOk());
    }

    @BeforeEach
    void pretendAi() {
        when(ai.transcribe(any(), eq("unknown")))
                .thenReturn(
                        new Transcript(
                                "Add salt. Wait 2 minutes.",
                                "en-IN",
                                List.of(
                                        new Spoken("Add", 0, 0.4),
                                        new Spoken("salt.", 0.4, 1),
                                        new Spoken("Wait", 1.2, 1.5),
                                        new Spoken("2", 1.5, 1.7),
                                        new Spoken("minutes.", 1.7, 2))));
        when(ai.translateForVoice(anyList(), eq("en-IN"), eq("hi-IN")))
                .thenReturn(List.of("नमक डालें।", "2 मिनट रुकें।"));
        when(ai.speak(anyString(), eq("hi-IN"), anyDouble(), eq(LanguageAi.Sound.WAV)))
                .thenReturn(sound(0.5));
    }

    /** A WAV file with a steady tone. */
    private static byte[] sound(double seconds) {
        short[] samples = new short[(int) (seconds * 16000)];
        Arrays.fill(samples, (short) 4000);
        return new Wav(16000, samples).toFile();
    }

    private static MockMultipartFile video(byte[] file) {
        System.arraycopy("ftypisom".getBytes(), 0, file, 4, 8);
        return new MockMultipartFile("video", "lesson.mp4", "video/mp4", file);
    }

    private JsonNode send(RequestBuilder request, int status) throws Exception {
        byte[] reply =
                authorized(request)
                        .andExpect(status().is(status))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray();
        return reply.length == 0 ? null : json.readTree(reply);
    }

    private MockHttpServletRequestBuilder postJson(String path, Object body) {
        return post("/api/lessons" + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body));
    }

    private int uploads;

    /** Every call uploads a different video. */
    private JsonNode uploadLesson() throws Exception {
        return uploadLesson(different(new byte[64]));
    }

    private byte[] different(byte[] file) {
        java.nio.ByteBuffer.wrap(file).putLong(16, System.nanoTime()).putInt(24, uploads++);
        return file;
    }

    private JsonNode uploadLesson(byte[] file) throws Exception {
        return send(
                multipart("/api/lessons")
                        .file(video(file))
                        .file(new MockMultipartFile("sound", sound(3))),
                201);
    }

    @Test
    void consentAndSeparateVoiceCaches() throws Exception {
        byte[] content=different(new byte[256]);
        send(multipart("/api/lessons").file(video(content)).file(new MockMultipartFile("sound",sound(3)))
            .param("cloneVoice","true"),400);
        var plain=uploadLesson(content).path("lesson");
        assertFalse(plain.path("cloned").asBoolean());
        var clone=send(multipart("/api/lessons").file(video(content)).file(new MockMultipartFile("sound",sound(3)))
            .param("cloneVoice","true").param("voiceConsent","true"),201).path("lesson");
        assertTrue(clone.path("cloned").asBoolean());
        when(ai.cloneSpeech(anyString(),eq("hi-IN"),any(byte[].class))).thenReturn(sound(.5));
        String base="/api/lessons/"+clone.path("key").asString()+"/voices/hi-IN/sound";
        send(post(base),200);
        send(post(base),200);
        verify(ai,times(2)).cloneSpeech(anyString(),eq("hi-IN"),any(byte[].class));
        send(get("/api/lessons/"+plain.path("key").asString()+"/voices/hi-IN/sound"),404);
    }

    @Test
    void aLearnerOpensTheLessonWithTheKeyAndHearsAnotherLanguage() throws Exception {
        String key = uploadLesson().path("lesson").path("key").asString();

        // Small letters and missing dashes are fine.
        String typed = key.toLowerCase().replace("-", "");
        JsonNode lesson = send(get("/api/lessons/" + typed), 200);
        assertEquals("en-IN", lesson.path("language").asString());
        assertEquals("Wait 2 minutes.", lesson.path("lines").path(1).path("text").asString());

        String voice = "/api/lessons/" + key + "/voices/hi-IN";
        send(get(voice + "/sound"), 404);
        assertEquals("नमक डालें।", send(post(voice + "/words"), 200).path(0).path("text").asString());
        send(post(voice + "/sound"), 200);
        send(post(voice + "/sound"), 200);
        authorized(get(voice + "/sound"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("audio/wav"));
        // Made once, then used again.
        verify(ai, times(1)).translateForVoice(anyList(), anyString(), anyString());
        verify(ai, times(2)).speak(anyString(), eq("hi-IN"), anyDouble(), any());
        send(post("/api/lessons/" + key + "/voices/xx-IN/words"), 400);

        authorized(get("/api/lessons/" + key + "/video").header("Range", "bytes=0-9"))
                .andExpect(status().isPartialContent())
                .andExpect(content().contentType("video/mp4"));
    }

    @Test
    void aQuestionWithoutAnAnswerGoesToTheTutorAndComesBack() throws Exception {
        JsonNode created = uploadLesson();
        String path = "/" + created.path("lesson").path("key").asString();
        String tutorKey = created.path("tutorKey").asString();
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(LineAnswer.NOT_COVERED);

        JsonNode asked =
                send(
                        postJson(
                                path + "/questions",
                                Map.of("question", "कितना नमक?", "language", "hi-IN")),
                        200);
        assertFalse(asked.path("covered").asBoolean());
        String id = asked.path("id").asString();

        String flagged = "/api/lessons" + path + "/flagged";
        send(get(flagged), 400);
        send(get(flagged).header("X-Tutor-Key", "guess"), 403);
        // The tutor sees it only after the learner chose the tutor.
        assertEquals(0, send(get(flagged).header("X-Tutor-Key", tutorKey), 200).size());
        JsonNode sent = send(post("/api/lessons" + path + "/questions/" + id + "/tutor"), 200);
        assertTrue(sent.path("waiting").asBoolean());
        JsonNode waiting = send(get(flagged).header("X-Tutor-Key", tutorKey), 200);
        assertEquals("कितना नमक?", waiting.path(0).path("question").asString());

        when(ai.translate("One spoon.", "en-IN", "hi-IN")).thenReturn("एक चम्मच।");
        Map<String, String> answer = Map.of("text", "One spoon.");
        String address = path + "/questions/" + id + "/answer";
        send(postJson(address, answer).header("X-Tutor-Key", "guess"), 403);
        send(postJson(address, answer).header("X-Tutor-Key", tutorKey), 200);

        JsonNode later = send(get("/api/lessons" + path + "/questions/" + id), 200);
        assertTrue(later.path("covered").asBoolean());
        assertTrue(later.path("byTutor").asBoolean());
        assertEquals("एक चम्मच।", later.path("answer").asString());
    }

    @Test
    void theAiModelAnswersOnlyWhenTheLearnerChoosesIt() throws Exception {
        String path = "/" + uploadLesson().path("lesson").path("key").asString();
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(LineAnswer.NOT_COVERED);
        when(ai.answerFreely(anyList(), eq("Why salt?"), eq("en-IN"))).thenReturn("For taste.");

        JsonNode asked =
                send(
                        postJson(
                                path + "/questions",
                                Map.of("question", "Why salt?", "language", "en-IN")),
                        200);
        verify(ai, never()).answerFreely(anyList(), anyString(), anyString());
        String question = "/api/lessons" + path + "/questions/" + asked.path("id").asString();

        JsonNode answer = send(post(question + "/ai"), 200);
        assertEquals("For taste.", answer.path("answer").asString());
        assertTrue(answer.path("byAi").asBoolean());
        // The learner can still ask the tutor.
        assertTrue(send(post(question + "/tutor"), 200).path("waiting").asBoolean());
    }

    @Test
    void sampleQuestionsAreWrittenOnceAndAlwaysHaveAnAnswer() throws Exception {
        String path = "/" + uploadLesson().path("lesson").path("key").asString();
        when(ai.suggestQuestions(anyList(), eq("en-IN")))
                .thenReturn(List.of(new Idea("How long do I wait?", "Wait 2 minutes.", 2)));
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(LineAnswer.NOT_COVERED);

        String samples = "/api/lessons" + path + "/suggestions/en-IN";
        assertEquals("How long do I wait?", send(post(samples), 200).path(0).asString());
        send(post(samples), 200);
        verify(ai, times(1)).suggestQuestions(anyList(), anyString());

        JsonNode reply =
                send(
                        postJson(
                                path + "/questions",
                                Map.of("question", "How long do I wait?", "language", "en-IN")),
                        200);
        assertEquals("Wait 2 minutes.", reply.path("answer").asString());
        assertEquals(1.2, reply.path("at").asDouble());
    }

    @Test
    void theSameVideoIsProcessedOnlyOnce() throws Exception {
        byte[] file = different(new byte[64]);
        JsonNode first = uploadLesson(file.clone());
        JsonNode second = uploadLesson(file.clone());
        String a = "/api/lessons/" + first.path("lesson").path("key").asString();
        String b = "/api/lessons/" + second.path("lesson").path("key").asString();
        assertNotEquals(a, b);
        verify(ai, times(1)).transcribe(any(), anyString());

        send(post(a + "/voices/hi-IN/sound"), 200);
        send(post(b + "/voices/hi-IN/sound"), 200);
        verify(ai, times(1)).translateForVoice(anyList(), anyString(), anyString());

        // Deleting one lesson leaves the other one whole.
        send(delete(a).header("X-Tutor-Key", first.path("tutorKey").asString()), 204);
        send(get(a), 404);
        authorized(get(b + "/video")).andExpect(status().isOk());
        authorized(get(b + "/voices/hi-IN/sound")).andExpect(status().isOk());
    }

    @Test
    void theOldestLessonMakesRoomForANewOne() throws Exception {
        String first =
                uploadLesson(different(new byte[700_000])).path("lesson").path("key").asString();
        String second =
                uploadLesson(different(new byte[700_000])).path("lesson").path("key").asString();

        send(get("/api/lessons/" + first), 404);
        send(get("/api/lessons/" + second), 200);
    }

    @Test
    void anAnswerPointsToTheSentenceInTheVideo() throws Exception {
        String path = "/" + uploadLesson().path("lesson").path("key").asString();
        when(ai.answerFromLines(anyList(), anyString(), anyString()))
                .thenReturn(new LineAnswer("Wait for 2 minutes.", 2));

        JsonNode reply =
                send(
                        postJson(
                                path + "/questions",
                                Map.of("question", "How long?", "language", "en-IN")),
                        200);

        assertEquals("Wait for 2 minutes.", reply.path("answer").asString());
        assertEquals("Wait 2 minutes.", reply.path("quote").asString());
        assertEquals(1.2, reply.path("at").asDouble());
        send(postJson(path + "/questions", Map.of("question", " ", "language", "en-IN")), 400);
    }

    @Test
    void longLessonsKeepEverySampleAndTheOriginalWordTimes() throws Exception {
        int[] heard = {0};
        when(ai.transcribe(any(), anyString())).thenAnswer(call -> {
            LanguageAi.Recording recording = call.getArgument(0);
            Wav clip = Wav.read(recording.audio());
            assertTrue(clip.seconds() < 30);
            assertEquals(heard[0] == 0 ? "unknown" : "en-IN", call.getArgument(1, String.class));
            heard[0] += clip.samples().length;
            return new Transcript("End.", "en-IN",
                    List.of(new Spoken("End.", clip.seconds() - 1, clip.seconds())));
        });
        JsonNode lesson = send(multipart("/api/lessons")
                .file(video(different(new byte[64])))
                .file(new MockMultipartFile("sound", sound(120))), 201).path("lesson");
        assertEquals(120 * 16000, heard[0]);
        JsonNode lines = lesson.path("lines");
        assertEquals(119, lines.path(lines.size() - 1).path("start").asDouble(), 0.001);
    }

    @Test
    void wrongFilesAndLongVideosNeverReachTheAi() throws Exception {
        var sound = new MockMultipartFile("sound", sound(3));
        var text = new MockMultipartFile("video", "a.mp4", "video/mp4", "not a video".getBytes());
        send(multipart("/api/lessons").file(text).file(sound), 415);
        send(
                multipart("/api/lessons")
                        .file(video(new byte[64]))
                        .file(new MockMultipartFile("sound", sound(121))),
                413);
        send(
                multipart("/api/lessons")
                        .file(video(new byte[64]))
                        .file(new MockMultipartFile("sound", new Wav(16000, new short[16000]).toFile())),
                400);
        verifyNoInteractions(ai);
    }

    @Test
    void onlyTheTutorCanDeleteALesson() throws Exception {
        JsonNode created = uploadLesson();
        String path = "/api/lessons/" + created.path("lesson").path("key").asString();
        send(delete(path).header("X-Tutor-Key", "guess"), 403);
        send(delete(path).header("X-Tutor-Key", created.path("tutorKey").asString()), 204);
        send(get(path), 404);
        send(get(path + "/video"), 404);
        send(get("/api/lessons/AAAA-BBBB-CCCC"), 404);
    }
}
