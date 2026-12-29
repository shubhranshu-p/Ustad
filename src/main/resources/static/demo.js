// The demo page: the chicken video in two languages, and questions about it.
// chicken.json holds the sentences with their times, in every language.
// words.json holds the words of the question box. The locked tour reads all answers from the same saved lesson.
import { $, add, choose, fly, languages, load, wait } from '/common.js'
import { forgetActive, Player, startPlayers } from '/player.js'
import { preloadAnswers, ask, clearQuestions, mark, setLanguage, showAnswer, startQuestions } from '/questions.js'

const name = 'chicken'
preloadAnswers('/demo/reply-en.m4a','/demo/reply-gu.m4a','/demo/ai-en.m4a')
const odiaAnswer = new Audio('/demo/answer-show.m4a')
odiaAnswer.preload = 'auto'
const [video, words] = await Promise.all([load(`/demo/${name}.json`), load('/demo/words.json')])
const linesIn = (code) => video.lines.map((line) => ({ start: line.start, text: line.text[code] }))
const all = Object.keys(languages)

$('#title').textContent = 'Demo'
for (const caption of document.querySelectorAll('.video-caption')) {
  caption.textContent = 'Easy 10-minute chicken for gym-goers'
}
$('#original h2').textContent = languages[video.source]

// ---------- The two videos ----------

export const original = new Player($('#original'), $('.transcript.original'))
export const dubbed = new Player($('#dubbed'), $('.transcript.dubbed'))
for (const player of [original, dubbed]) player.open(video.video, video.length)
original.read(linesIn(video.source), video.source)

choose($('#voice'), all.filter((code) => code !== video.source), setVoice)
choose($('#reading'), all, (code) => dubbed.read(linesIn(code), code))
choose($('#asking'), all, setQuestions)

/** Changes the language of the second video. Its transcript follows, until you pick another language for it. */
export function setVoice(code) {
  $('#voice').value = $('#reading').value = code
  if (dubbed.sound !== dubbed.voice) dubbed.speak('/demo/chicken-show.m4a')
  dubbed.read(linesIn(code), code)
}

export function setQuestions(code) {
  setLanguage(code, video.questions[code])
}

// ---------- Questions ----------

startQuestions({
  words,
  send: (question, clip, code) => {
    const saved = video.saved.find(item => item.language === code && item.question === question)
    if (!saved) throw new Error('Missing saved demo answer.')
    if (!saved.line) return { question, covered: false }
    // The ingredients summary references the first line that lists ingredients.
    const line = video.lines[saved.line - 1] ?? video.lines[video.ingredients.line]
    return { question, answer: saved.answer, quote: line.text[video.source], at: line.start,
      covered: true, audio: clip ? null : `/demo/reply-${code.slice(0,2)}.m4a`, speechFile: clip ? odiaAnswer : null }
  },
  covered: (box, result, say) => showAnswer(box, result, say, dubbed, video.source),
  tutor: showSteps,
  original: () => ({ lines: video.lines.map((line) => line.text[video.source]), language: video.source }),
  ai: async (result, language) => ({audio: "/demo/ai-en.m4a", ...video.estimates.find(item => item.language === language && item.question === result.question)}),
  picked: (item) => ask(item.text),
  keep: false,
})

/** The video does not have the answer, so the question goes to the tutor. In the demo nothing is really sent. */
async function showSteps(box, result, say, item) {
  if (item) mark(item, 'unanswered')
  const steps = add(box, 'ol', 'steps')
  const items = [say.step1, say.step2, say.step3].map((text) => {
    const item = add(steps, 'li', 'later')
    add(item, 'span', '', text)
    return item
  })
  add(box, 'small', '', 'Demo: nothing is really sent.').lang = 'en'
  await wait(700)
  if (!box.contains(steps)) return // another question was asked in the meantime
  items[0].classList.remove('later')
  await fly(result.question, $('#answer'), original.box)
  const inbox = $('.inbox')
  inbox.hidden = false
  inbox.dataset.count = Number(inbox.dataset.count || 0) + 1
  inbox.textContent = inbox.dataset.count === '1' ? '1 question for the tutor' : `${inbox.dataset.count} questions for the tutor`
  inbox.classList.remove('flash')
  void inbox.offsetWidth // lets the flash start again for the next question
  inbox.classList.add('flash')
  await wait(1300)
  items[1].classList.remove('later')
  await wait(1500)
  items[2].classList.remove('later')
}

/** Puts everything back as it was when the page opened. */
export function clear() {
  for (const player of [original, dubbed]) {
    player.pause()
    player.go(0)
    player.showTranscript(false)
  }
  forgetActive()
  setVoice('en-IN')
  clearQuestions()
  setQuestions('en-IN')
  $('.inbox').hidden = true
  $('.inbox').dataset.count = 0
}

setVoice('en-IN')
setQuestions('en-IN')
startPlayers()

export { video }
