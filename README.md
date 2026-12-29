# Ustad

**Hear any video in your language, and ask it questions.**

- **Live app:** [ustad-production-bacc4c88.up.railway.app](https://ustad-production-bacc4c88.up.railway.app/)
- **Demo video:** [Watch on YouTube](https://youtu.be/55Zh3VYbRJ8?si=su9qVSBOYnXBdkXI)

**The problem.** You find a great video that teaches a skill. It is in a language you don't speak, and it can't answer your questions.

**Our solution.** Ustad gives the video a new voice in any of 11 languages and answers questions from what the teacher said. If the video has no answer, Ustad says so. Then the learner can ask the teacher, or Sarvam's AI model.

Built as an **MVP** for the Sarvam AI Year-End Hackathon 2026, in the track "Learn a New Skill".

## What you can do

1. **Watch the demo.** A Hindi cooking video plays, then speaks English, Odia and Gujarati. Four questions follow, including a spoken Odia question with its text on screen. The last question is not in the video, so Sarvam AI gives an estimate, and then the question goes to the tutor.
2. **See How It Works.** Walks through a tutor entering a title and description, uploading the bicycle repair sample and previewing ten seconds. A learner enters the shared key, hears three lines in Hindi, and tries a Hindi answer, a spoken price question, and a voice follow-up inside Sarvam AI using an illustrative inner tube price. Both sign-ins are simulated (judges sign in once for both roles), and the tour ends with the five Sarvam technologies used. Both guided tours use saved clips and answers, including a sample bicycle lesson key; only Try it yourself uses live Sarvam credits during playback and Q&A.
3. **Try it yourself as a tutor.** Sign in with the shared judge account. Upload a short video, or use the sample "How to Fix a Bicycle Tyre Puncture". You get a lesson key after the upload.
4. **Try it yourself as a learner.** Switch to Learner in the same session. Enter the key, choose a language, listen, and ask by typing or speaking.
5. **Get an answer that is not in the video.** The learner chooses: ask the tutor, or ask Sarvam AI.
   - The tutor answers in their own language, and the learner reads it in theirs. The next learner who asks gets that answer at once.
   - Sarvam AI answers at once. A popup shows what it gets, the transcript of the original video and the question, and then its answer. It answers from what it knows, and gives an estimate when nobody can know the exact number. The popup says that this answer is not from the video.

The guided tours are public. Try it yourself requires judge sign-in.

## How it uses Sarvam

| Sarvam API | Model | What Ustad does with it |
| --- | --- | --- |
| Speech to text | `saaras:v4` | Writes down the video with the time of every word. Also hears spoken questions. |
| Chat | `sarvam-105b` | Translates each sentence so that it fits the time the speaker took. Finds the sentence that answers a question. Writes sample questions about the terms in the video. Answers what the video does not, if the learner wants that. |
| Text to speech | `bulbul:v3` | Narrates live lessons. |
| Instant Voice Cloning | Sarvam Voice Cloning | Dubs authorized uploads and powers saved showcase narration. |
| Translate | `sarvam-translate:v1` | Brings questions and answers from the learner's language to the tutor's, and back. |

Languages: English, Hindi, Bengali, Gujarati, Kannada, Malayalam, Marathi, Odia, Punjabi, Tamil and Telugu.

## How it works

```text
Browser                         Spring Boot                               Sarvam
-------                         -----------                               ------
video + its sound (WAV)  --->   LessonController -> LessonService  --->   speech to text
lesson key               <---   lesson and sentences saved in MySQL
key + language           --->   translate once, then VoiceMaker    --->   chat, text to speech
new voice (WAV)          <---   sentences placed at their times, saved
question                 --->   answer from the sentences only     --->   chat
answer, or a flag        <---   no sentence has it? The learner asks
                                the tutor or Sarvam AI
```

- **Voice timing.** Sentences follow the source timestamps. Standard narration can retry at a faster pace. If a sentence runs long, the next one waits for it to finish.
- **Answers come from the video.** The model must name the sentence that has the answer. If it cannot, the question is flagged. The page links to that moment in the video.
- **Saved lesson audio.** Translations and voices are saved, so the next learner gets them at once and they cost nothing.
- **Two keys.** The lesson key opens a lesson. The tutor key stays in the tutor’s browser tab until sign-out or the end of that tab’s session, and the database keeps only its SHA-256 fingerprint.

### Where things are

| Folder | What is in it |
| --- | --- |
| `src/main/java/ustad/web` | The REST API, error messages and page headers |
| `src/main/java/ustad/lesson` | Lessons, voices, questions, and the database classes |
| `src/main/java/ustad/ai` | The Sarvam client behind the `LanguageAi` interface, and the daily budget |
| `src/main/resources/static` | The pages: plain HTML, CSS and JavaScript |
| `src/test/java` | Tests with a pretend AI. They need no key |
| `tools` | Scripts that made the voices and the intro of the demo |

### The API

Sign in by posting JSON with username and password to `/api/session`. Keep the session cookie. Send `X-Ustad: 1` on all writes, including login and logout. GET checks the session and DELETE signs out. All lesson and showcase APIs require the session. Public tours use static media and local example data. The walkthrough key only works inside that walkthrough.

| Request | What it does |
| --- | --- |
| `POST /api/lessons` | Uploads a video. Returns the lesson key and the tutor key |
| `GET /api/lessons/{key}` | The lesson with its sentences and times |
| `GET /api/lessons/{key}/video` | The video |
| `POST /api/lessons/{key}/voices/{language}/words` | Translates the sentences |
| `POST /api/lessons/{key}/voices/{language}/sound` | Makes the voice. `GET` returns it |
| `POST /api/lessons/{key}/questions` | Asks a typed question. `/voice` takes a recording |
| `POST /api/lessons/{key}/questions/{id}/listen` | Narrates a saved answer as MP3 |
| `POST /api/lessons/{key}/suggestions/{language}` | Sample questions about the video |
| `POST /api/lessons/{key}/questions/{id}/tutor` | Sends a question without an answer to the tutor |
| `POST /api/lessons/{key}/questions/{id}/ai` | Lets Sarvam's AI model answer it |
| `GET /api/lessons/{key}/questions/{id}` | Looks whether the tutor has answered |
| `GET /api/lessons/{key}/flagged` | The questions for the tutor. Needs `X-Tutor-Key` |
| `POST /api/lessons/{key}/questions/{id}/answer` | The tutor's answer. Needs `X-Tutor-Key` |
| `DELETE /api/lessons/{key}` | Deletes the lesson, its files and its questions. Needs `X-Tutor-Key` |

Try them with [requests.http](requests.http).

## Run it on your computer

You need Java 17, MySQL 8 and a [Sarvam API key](https://dashboard.sarvam.ai).

```sql
CREATE DATABASE ustad CHARACTER SET utf8mb4;
CREATE USER 'ustad'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT ALL ON ustad.* TO 'ustad'@'localhost';
```

```bash
export JUDGE_USERNAME=judge
read -rsp "Judge password " JUDGE_PASSWORD
export JUDGE_PASSWORD
export SARVAM_API_KEY=your-key
export DATABASE_PASSWORD=choose-a-password
./mvnw spring-boot:run
```

Open http://localhost:8080. The tables are created at the first start.

With Docker, copy `.env.example` to `.env`, fill it in, and run `docker compose up --build`.

### Settings

| Variable | Default | Meaning |
| --- | --- | --- |
| `JUDGE_USERNAME`, `JUDGE_PASSWORD` | none | Set privately. Live access stays closed if either is missing. |
| `SARVAM_API_KEY` | none | Your key. It stays on the server |
| `DATABASE_URL` | `jdbc:mysql://localhost:3306/ustad` | Where MySQL is. It must start with `jdbc:mysql://` |
| `DATABASE_USER`, `DATABASE_PASSWORD` | `ustad`, empty | The MySQL login |
| `DAILY_LIMIT` | `1500` | The most Sarvam calls in one day for all visitors together. `0` switches live features off, and both guided tours still work from saved examples |
| `DATA_DIR` | `data` | The folder for videos and voices |
| `DATA_LIMIT_MB` | `350` | When all lessons together get bigger than this, the oldest ones are deleted |
| `HOST`, `PORT` | `127.0.0.1`, `8080` | Use `HOST=0.0.0.0` on a hosting site |
| `SERVER_SERVLET_SESSION_COOKIE_SECURE` | `false` | Set to `true` on HTTPS hosts so browsers allow session cookies and microphone access |

### Tests

```bash
./mvnw test
```

## Put it online

The `Dockerfile` works on any site that runs containers. Give it the variables above, connect a MySQL database, and connect a volume at `/app/data`. Without the volume, uploaded videos are gone after the next deployment. Use HTTPS and set SERVER_SERVLET_SESSION_COOKIE_SECURE=true on the host, because browsers allow the microphone only there.

Judge sessions expire after 30 idle minutes. Sign out after testing. Keep the shared credentials outside source control and rotate them after judging. The daily limit counts API calls per running instance and resets on restart. It is not a rupee spending cap.

## Good to know

- The same video is processed only once. If it is uploaded again, Ustad uses the transcript, the voices and the sample questions from before. The new lesson still gets its own key.
- For longer clips, Ustad transcribes audio in short segments and restores the original timestamps.
- A signed-in judge with the lesson key can open that lesson. The tutor can delete it at any time. When the disk gets full, the oldest lessons are deleted.
- The guided tours use pre-generated cloned voices for the two intro translations, three cooking lines, video answers and the opening bicycle repair instructions. Additional AI answers use Bulbul. Live lessons use Bulbul unless the tutor opts into cloning and confirms permission. For consented uploads, Ustad keeps a short reference with the video and sends it to Sarvam when dubbing. Standard and cloned tracks have separate caches.
- AI can make mistakes. Check anything about safety with the teacher.

## Video credits

- **Intro & cooking demo video:** Dhanush Amin ([@dhanushamin8420](https://youtube.com/shorts/hPqfbYTReW8?si=VbxqM56ECMNrn_Zc))
- **Bicycle tyre puncture repair video:** Decathlon India YouTube channel ([@decathlon_india](https://www.youtube.com/@decathlon_india/shorts))

## Next

- Everyone uses their own Sarvam key, after the hackathon.
- Longer videos, with Sarvam's batch speech to text.
- Other AI services behind the same `LanguageAi` interface.
