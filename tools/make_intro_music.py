"""Writes the quiet music of the intro as a WAV file: soft chords and plucked notes, made from sine waves.

  python3 tools/make_intro_music.py music.wav
"""

import array, math, random, sys, wave

RATE = 24000
LEAD = 6.2  # the problem comes first; all other times count from the end of it, as in intro.js
LENGTH = LEAD + 38.0
left = [0.0] * int(RATE * LENGTH)
right = [0.0] * int(RATE * LENGTH)

NOTES = {name: i for i, name in enumerate(["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"])}


def pitch(name):
    """The frequency of a note such as F#4."""
    return 440 * 2 ** ((NOTES[name[:-1]] + 12 * int(name[-1]) - 57) / 12)


def tone(start, length, frequency, volume, attack, release, partials, side=0.0, fade=0.0):
    first, count = int((start + LEAD) * RATE), int(length * RATE)
    for number, share in partials:
        step = 2 * math.pi * frequency * number / RATE
        turn = random.random() * 6.28
        for i in range(min(count, len(left) - first)):
            t = i / RATE
            shape = min(1, t / attack) * min(1, (length - t) / release)
            if fade:
                shape *= math.exp(-t * fade * number ** 0.6)
            value = volume * share * shape * math.sin(turn + step * i)
            left[first + i] += value * (1 - side)
            right[first + i] += value * (1 + side)


def chord(start, length, names, volume):
    for i, name in enumerate(names):
        for shift in (-0.6, 0.7):  # two slightly different pitches sound warmer than one
            tone(start, length, pitch(name) + shift, volume, 1.1, 1.2, [(1, 1), (2, 0.22), (3, 0.06)], 0.35 * (-1) ** i)


def pluck(start, name, volume, side=0.0):
    tone(start, 2.6, pitch(name), volume, 0.004, 0.4, [(1, 1), (2, 0.35), (3, 0.14), (4, 0.05)], side, 2.4)


random.seed(7)
chord(-6.2, 4.0, ["B1", "F#2", "D3"], 0.030)  # the problem
chord(-2.8, 3.8, ["G1", "D2", "B2"], 0.030)
chord(0.0, 5.4, ["D2", "A2", "D3"], 0.020)
chord(4.6, 4.8, ["B1", "F#2", "D3", "F#3"], 0.022)
chord(8.4, 4.2, ["G1", "D2", "B2", "D3", "A3"], 0.022)
chord(11.7, 4.8, ["A1", "E2", "A2", "C#3", "E3"], 0.030)
chord(15.6, 3.8, ["G1", "D2", "G2", "B2", "F#3"], 0.030)
chord(19.0, 3.4, ["B1", "F#2", "D3", "A3"], 0.028)
chord(21.9, 3.4, ["G1", "D2", "B2", "D3"], 0.030)
chord(24.8, 4.2, ["E2", "B2", "G3"], 0.030)
chord(28.4, 4.4, ["A1", "E2", "A2", "C#3", "E3"], 0.028)
chord(32.4, 5.4, ["D2", "A2", "D3", "F#3", "A3"], 0.042)

for at, name in ((-5.9, "F#4"), (-4.4, "D4"), (-2.5, "B3")):  # its three lines
    pluck(at, name, 0.09)
for i, name in enumerate(["F#4", "D4", "B4", "D4", "F#4", "A4", "D5"]):  # under the second voice
    pluck(4.75 + i * 0.52, name, 0.020, 0.3 * (-1) ** i)
for i, name in enumerate(["B4", "G4", "D5", "G4", "B4", "A4"]):  # under the third voice
    pluck(8.45 + i * 0.52, name, 0.020, 0.3 * (-1) ** i)
for i, name in enumerate(["D4", "E4", "F#4", "A4", "B4", "D5", "E5", "F#5", "A5", "B5", "D6"]):  # one note for each language
    pluck(11.9 + i * 0.22, name, 0.095 - i * 0.004, -0.5 + i * 0.1)
for at in (16.0, 19.05, 21.95):  # three questions, each with its answer
    pluck(at, "B4", 0.05)
    pluck(at + 0.75, "D5", 0.10)
    pluck(at + 0.89, "G5", 0.08, 0.2)
pluck(24.85, "B4", 0.05)  # the question without an answer
pluck(25.7, "E3", 0.16)
pluck(25.92, "D3", 0.16)
for at, name in ((26.7, "A4"), (27.8, "B4"), (28.9, "E5")):  # what happens to it
    pluck(at, name, 0.06)
for i, name in enumerate(["D4", "A4", "D5", "F#5", "A5"]):
    pluck(32.5 + i * 0.13, name, 0.09 - i * 0.008, -0.3 + i * 0.15)

samples = array.array("h")
for a, b in zip(left, right):
    samples.append(int(max(-1, min(1, a)) * 32767))
    samples.append(int(max(-1, min(1, b)) * 32767))
with wave.open(sys.argv[1], "wb") as sound:
    sound.setnchannels(2)
    sound.setsampwidth(2)
    sound.setframerate(RATE)
    sound.writeframes(samples.tobytes())
