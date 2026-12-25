# USTAD

**Teach in your language. Learn in yours.**

A bicycle mechanic can explain how to find a puncture in a few seconds. What if someone who speaks a different language could follow those instructions and ask a question halfway through the repair?

USTAD is a voice-first learning project for the **Learn a New Skill** track of the [Sarvam Year-End Hackathon](https://www.sarvam.ai/year-end-hackathon).

## Day 1

The first prototype focuses on transcription. [Transcribe.java](./Transcribe.java) sends a short voice recording to Sarvam's Saaras speech-to-text API and prints the JSON response. The [concept teaser](./ustad-teaser.mp4) illustrates the intended learning experience. A working app demo will follow.

## Try transcription

You'll need JDK 17 or newer, a Sarvam API key and a short recording you have permission to send to Sarvam. Use an M4A, WAV or MP3 file under 30 seconds. API usage may incur charges.

1. Open a terminal in the folder containing `Transcribe.java`.
2. Run the command below, replacing the example path with your recording.
3. Enter your key at the hidden prompt. Alternatively, provide it through the `SARVAM_API_KEY` environment variable. Keep keys and private recordings out of Git.

```sh
java Transcribe.java "$HOME/Desktop/lesson.m4a"
```

Look for `transcript` and `language_code` in the response. Compare the words with the original recording, particularly tool names and the order of the steps.

[Speech-to-text API reference](https://docs.sarvam.ai/api-reference/speech-to-text/transcribe)

## Next steps

- Turn an expert's transcript into a sequence of practical steps.
- Let the learner read or hear each step in their preferred language.
- Answer follow-up questions using the expert's lesson.
