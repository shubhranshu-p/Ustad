// The demo that plays by itself: the original, then the same video in three languages,
// then two typed questions and one by voice in Odia. The last question is not
// in the video, so Sarvam AI makes an estimate, and then it goes to the tutor.
// After that, try-show.js carries on with the real page. The pointer makes no sounds.
import { $, nameOf } from '/common.js'
import { clear, dubbed, original, setQuestions, setVoice, video } from '/demo.js'
import { inviteToWalkthrough } from '/invite.js'
import { ask, showListening, speech } from '/questions.js'
import { playTour, stopTour } from '/tour.js'

// One language for each of the first three sentences.
const odiaPrompt = new Audio('/demo/ask/od-IN-4.m4a')
odiaPrompt.preload = 'auto'
const voices = ['en-IN', 'od-IN', 'gu-IN']

// Which question to ask in which language, by its number on the page.
// "voice" plays a recorded question from demo/ask and plays its saved Odia answer.
const questions = [
  { code: 'en-IN', number: 1 },
  { code: 'gu-IN', number: 2 },
  { code: 'od-IN', number: 4, voice: true },
  { code: 'en-IN', number: 9, unanswered: true },
]

export async function startShow() {
  if (await playTour(perform)) inviteToWalkthrough()
}

async function perform({ until, rest, point, say, play, pause, follow, askSarvamAi }) {
  clear()
  const lines = video.lines

  say('The original, in Hindi', '#original video')
  await rest(700)
  play(original)
  await until(() => original.sound.currentTime >= lines[1].start - 0.2)
  pause()
  original.go(0)

  original.showTranscript(true)
  dubbed.showTranscript(true)
  for (const [i, code] of voices.entries()) {
    say(i ? `Now in ${nameOf(code)}` : `The same video, in ${nameOf(code)}`, '#voice', i === 0 ? 'clone' : null)
    await rest(450)
    setVoice(code)
    // Only the voice moves to the next sentence. The picture stays until it plays, so there is no jump.
    dubbed.sound.currentTime = i ? lines[i].start - 0.03 : 0
    await rest(650)
    await until(() => dubbed.sound.readyState >= 3)
    point($('#dubbed video'))
    play(dubbed)
    const early = i ? 0.06 : 0.2 // the video goes dark for a moment after the first sentence
    const end = lines[i + 1] ? lines[i + 1].start - early : video.length - 0.15
    await until(() => dubbed.sound.currentTime >= end || dubbed.sound.ended)
    pause()
  }
  await rest(500)

  original.showTranscript(false)
  dubbed.showTranscript(false)
  say('Ask about the video', '#ask')
  await rest(450)
  let language = 'en-IN'
  for (const { code, number, voice, unanswered } of questions) {
    if (code !== language) {
      language = code
      say(`Ask in ${nameOf(code)}`, '#asking')
      await rest(code === 'gu-IN' ? 150 : 500)
      setQuestions(code)
      await rest(code === 'gu-IN' ? 180 : 700)
    }
    if (voice) {
      say(`Ask in ${nameOf(code)}`, '#mic', 'saaras')
      await rest(900)
      await askAloud(odiaPrompt, video.questions[code][number - 1])
    } else {
      say(unanswered ? 'And if it is not in the video?' : `Ask in ${nameOf(code)}`, `#ideas button:nth-child(${number})`)
      await rest(unanswered ? 1600 : number === 1 ? 350 : 300)
      await ask(video.questions[code][number - 1])
    }
    point($('#ideas .open') ?? $('#answer')) // the arrow leads from the question to its answer
    if (!unanswered) {
      if (!voice) {
        if (code !== 'gu-IN') await rest(300)
        $('#answer .listen')?.click()
        follow(speech)
      }
      await until(() => !speech || speech.ended || speech.error, 18000)
      follow(null)
    }
    if (unanswered && $('.choices')) {
      await rest(850)
      say('Ask Sarvam AI, or ask the tutor', '.choices')
      await rest(1100)
      await askSarvamAi()
      const tutor = $('#answer .source') ?? $('.ask-tutor')
      say('You can still ask the tutor', '#answer')
      point(tutor)
      await rest(1300)
      tutor.click()
      say('It goes to the tutor', '#ideas .open')
    }
    await rest(unanswered ? 5800 : 850)
  }

  /** Plays a recorded question while the microphone glows, then cues the saved answer. */
  async function askAloud(clip, text) {
    if (clip.currentTime) clip.currentTime = 0
    follow(clip)
    showListening(true)
    $('#question').value = text
    point($('#question'))
    clip.play().catch(() => {})
    await until(() => {
      const wave = 0.45 + 0.4 * Math.sin(clip.currentTime * 17) * Math.cos(clip.currentTime * 5)
      $('#mic').style.setProperty('--level', wave)
      return clip.ended || clip.error
    })
    follow(null)
    showListening(false)
    $('#question').value = text
    await rest(1500)
    await ask(text, clip)
    $('#question').value = text
    say('Odia answer · AI-cloned voice', '#answer')
    follow(speech)
  }
}

$('#play-demo').onclick = startShow

export { stopTour as stopShow }
