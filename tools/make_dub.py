"""Makes the translated voices for the side-by-side demo.

Run it in three steps, so you can read and fix the words before they are spoken:

  python3 tools/make_dub.py listen    video.mp4 hi-IN demo.json
  python3 tools/make_dub.py translate demo.json en-IN ta-IN od-IN
  python3 tools/make_dub.py speak     demo.json en-IN ta-IN od-IN

listen     asks Sarvam for the words and their times.
translate  asks Sarvam to translate each sentence so that it fits the time the speaker took.
speak      asks Sarvam to say each sentence, fits it into that time, and saves one sound file
           for each language in a folder named after demo.json.

It needs SARVAM_API_KEY, and FFMPEG if ffmpeg is not installed. Every step uses credits.
A sentence that was already spoken is kept in .dub-cache, so running speak again costs nothing.
"""

import base64, hashlib, json, os, re, subprocess, sys, tempfile, urllib.error, urllib.request, uuid, wave
from pathlib import Path

API = "https://api.sarvam.ai"
FFMPEG = os.environ.get("FFMPEG", "ffmpeg")
VOICE = "shubh"  # one of Sarvam's ready-made voices, not a copy of the speaker
NAMES = {"hi-IN": "Hindi", "en-IN": "English", "od-IN": "Odia", "ta-IN": "Tamil", "te-IN": "Telugu",
         "bn-IN": "Bengali", "mr-IN": "Marathi", "gu-IN": "Gujarati", "kn-IN": "Kannada",
         "ml-IN": "Malayalam", "pa-IN": "Punjabi"}


def call(path, body, content_type="application/json"):
    data = body if isinstance(body, bytes) else json.dumps(body).encode()
    request = urllib.request.Request(API + path, data, {
        "api-subscription-key": os.environ["SARVAM_API_KEY"].strip(), "Content-Type": content_type})
    try:
        with urllib.request.urlopen(request, timeout=90) as reply:
            return json.load(reply)
    except urllib.error.HTTPError as problem:
        sys.exit(f"Sarvam said {problem.code}: {problem.read().decode()[:400]}")


def ffmpeg(*args):
    subprocess.run([FFMPEG, "-hide_banner", "-loglevel", "error", "-y", *map(str, args)], check=True)


def seconds(wav):
    with wave.open(str(wav)) as sound:
        return sound.getnframes() / sound.getframerate()


def hear(video, language, folder):
    """Speech to text. Returns every word with its start and end time."""
    wav = folder / "speech.wav"
    ffmpeg("-i", video, "-vn", "-ac", 1, "-ar", 16000, wav)
    if seconds(wav) > 30:
        sys.exit("Sarvam's quick speech-to-text takes at most 30 seconds. Use a shorter video.")
    edge = uuid.uuid4().hex
    fields = {"model": "saaras:v4", "mode": "transcribe", "language_code": language,
              "timestamp_granularity": "word"}
    form = "".join(f'--{edge}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'
                   for k, v in fields.items())
    form += (f'--{edge}\r\nContent-Disposition: form-data; name="file"; filename="speech.wav"\r\n'
             "Content-Type: audio/wav\r\n\r\n")
    body = form.encode() + wav.read_bytes() + f"\r\n--{edge}--\r\n".encode()
    return call("/speech-to-text", body, f"multipart/form-data; boundary={edge}")["words"]


def sentences(words):
    lines, current = [], []
    for word in words:
        current.append(word)
        if re.search(r"[।.?!]$", word["text"]):
            lines.append(current)
            current = []
    if current:
        lines.append(current)
    return [{"start": round(line[0]["start"], 2), "end": round(line[-1]["end"], 2),
             "text": " ".join(w["text"] for w in line)} for line in lines]


def save(path, demo):
    Path(path).write_text(json.dumps(demo, ensure_ascii=False, indent=2) + "\n")


def listen(video, language, output):
    with tempfile.TemporaryDirectory() as folder:
        folder = Path(folder)
        lines = sentences(hear(video, language, folder))
        length = seconds(folder / "speech.wav")
    for line in lines:
        line["text"] = {language: line["text"]}
        print(line["start"], line["text"][language])
    save(output, {"source": language, "length": round(length, 2), "lines": lines})


def translate(path, *languages):
    demo = json.loads(Path(path).read_text())
    source = demo["source"]
    for target in languages:
        task = [{"line": i, "text": line["text"][source], "english": line["text"].get("en-IN", ""),
                 "seconds": round(line["end"] - line["start"], 1)} for i, line in enumerate(demo["lines"])]
        reply = call("/v1/chat/completions", {
            "model": "sarvam-105b", "temperature": 0.2, "max_tokens": 4000, "reasoning_effort": None,
            "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content":
                    f"You translate the speech of a short video from {NAMES[source]} to {NAMES[target]} for dubbing. "
                    f"Write everyday spoken {NAMES[target]} in its own script, the way a friendly cook talks. "
                    "Keep every ingredient, amount, number and time exactly. Add nothing. Use digits for numbers. "
                    "Each line must be short enough to say in its number of seconds, so prefer short words. "
                    'Reply only with JSON like {"lines": ["first line", "second line"]}, one text per input line.'},
                {"role": "user", "content": json.dumps(task, ensure_ascii=False)}]})
        texts = json.loads(reply["choices"][0]["message"]["content"])["lines"]
        if len(texts) != len(demo["lines"]):
            sys.exit(f"{NAMES[target]} came back with a different number of lines. Please run it again.")
        print(f"\n{NAMES[target]}")
        for line, text in zip(demo["lines"], texts):
            line["text"][target] = text.strip()
            print("  ", text.strip())
    save(path, demo)


def say(text, language, pace, cache):
    """Text to speech. Returns a sound file without the silence before and after the words."""
    name = hashlib.sha256(f"{VOICE}|{language}|{pace:.2f}|{text}".encode()).hexdigest()[:20]
    wav = cache / f"{name}.wav"
    if not wav.exists():
        reply = call("/text-to-speech", {
            "model": "bulbul:v3", "speaker": VOICE, "text": text, "language_code": language,
            "pace": round(pace, 2), "output_audio_codec": "wav"})
        raw = cache / f"{name}.raw"
        raw.write_bytes(base64.b64decode(reply["audios"][0]))
        quiet = "silenceremove=start_periods=1:start_threshold=-45dB"
        ffmpeg("-i", raw, "-af", f"{quiet},areverse,{quiet},areverse", "-ac", 1, "-ar", 48000, wav)
        raw.unlink()
    return wav, seconds(wav)


def speak(path, *languages):
    demo = json.loads(Path(path).read_text())
    lines, total = demo["lines"], demo["length"]
    folder = Path(path).with_suffix("")
    cache = Path(".dub-cache")
    folder.mkdir(exist_ok=True)
    cache.mkdir(exist_ok=True)
    for language in languages:
        inputs, filters, report = [], [], []
        for i, line in enumerate(lines):
            until = lines[i + 1]["start"] if i + 1 < len(lines) else total
            room = until - line["start"] - 0.08
            pace = 1.1
            wav, length = say(line["text"][language], language, pace, cache)
            if length > room * 1.04:  # Too long, so ask for the same sentence a little faster.
                pace = min(1.5, round(pace * length / room, 2))
                wav, length = say(line["text"][language], language, pace, cache)
            squeeze = max(1.0, length / room)
            report.append(f"{i + 1}: {length:.1f}/{room:.1f}s x{pace * squeeze:.2f}")
            if squeeze > 1.15:
                sys.exit(f"{NAMES[language]} line {i + 1} takes {length:.1f}s but has {room:.1f}s. Shorten it in {path}.")
            inputs += ["-i", wav]
            filters.append(f'[{i}:a]atempo={squeeze:.4f},adelay={int(line["start"] * 1000)}[a{i}]')
        mix = "".join(f"[a{i}]" for i in range(len(lines)))
        filters.append(f"{mix}amix=inputs={len(lines)}:normalize=0,loudnorm=I=-16:TP=-1.5,"
                       f"apad=whole_dur={total:.3f}[voice]")
        ffmpeg(*inputs, "-filter_complex", ";".join(filters), "-map", "[voice]", "-c:a", "aac", "-b:a", "128k",
               "-ar", 48000, "-t", f"{total:.3f}", "-movflags", "+faststart", folder / f"{language}.m4a")
        print(f"{NAMES[language]:10} " + "  ".join(report))


if __name__ == "__main__":
    steps = {"listen": listen, "translate": translate, "speak": speak}
    if len(sys.argv) < 4 or sys.argv[1] not in steps:
        sys.exit(__doc__)
    steps[sys.argv[1]](*sys.argv[2:])
