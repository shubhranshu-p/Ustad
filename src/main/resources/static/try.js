// "Try it yourself". Left: a tutor uploads a video and gets a key. Right: a learner opens the lesson
// with that key, hears it in any language and asks questions. LessonController.java does the work.
import { $, add, addButton, choose, fly, languages, load, makeGlow, nameOf, wait } from '/common.js'
import { Player, startPlayers } from '/player.js'
import { preloadAnswers, listenButton, speech, ask, clearQuestions, mark, offer, openBox, openQuestions, sendTo, setLanguage, showAiAnswer, showAnswer, startQuestions, suggest } from '/questions.js'
import { signIn } from '/judge.js'
import { isPlaying } from '/tour.js'
import { soundOf } from '/voice.js'

// Capture the mode before try-show removes the hash. Never create a live lesson in a tour.
const walkthrough = location.hash === '#demo'
if (!walkthrough) await signIn()
else preloadAnswers('/demo/bike4-hi.m4a','/demo/ai-hi.m4a','/demo/price-hi.m4a')
$('#try').hidden = false
$('#key-slot').append($('#key'))
function sampleKey() {
  const alphabet = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'
  return Array.from(crypto.getRandomValues(new Uint8Array(12)), n => alphabet[n % alphabet.length])
    .join('').match(/.{4}/g).join('-')
}
export const followUp = 'मेरी माउंटेन बाइक का टायर 26 × 2.0 है। इसकी ट्यूब कितने की मिलेगी?'
export const price = { answer: 'डेकाथलॉन में ऐसी ट्यूब की कीमत करीब ₹399 है। दुकान के हिसाब से दाम बदल सकता है।', audio: '/demo/price-hi.m4a' }
const preview = {
  key: null, language: 'en-IN', seconds: 29.28,
  lines: [
    [0.2, "Got a flat tyre? Here's how to fix it in 30 seconds."],
    [4, 'Requirements: levers, solution, sandpaper and a patch.'],
    [10.35, 'With the help of levers, open the tyre.'],
    [13.25, 'Take out the tube and find the puncture.'],
    [16.36, 'Rub the surface with sandpaper.'],
    [19.9, 'Apply solution and wait 10 seconds.'],
    [22.25, 'Apply the patch and wait 10 seconds.'],
    [24.8, 'With the lever, fix it back in the same position.'],
    [27.6, "And now you're good to go."],
  ].map(([start, text]) => ({ start, text })),
  question: 'पैच लगाने के बाद कितनी देर रुकना चाहिए?',
  answer: 'पैच लगाने के बाद दस सेकंड रुकें।',
  estimate: 'नई ट्यूब की कीमत पहिए के आकार और ब्रांड पर निर्भर करती है। सही कीमत के लिए नज़दीकी साइकिल की दुकान से पूछें।',
}

const LONGEST = 120 // seconds
const LOOK_AGAIN = 4000 // how often to look for new questions and answers, in milliseconds
const all = Object.keys(languages)
const words = await load('/demo/words.json')

export const original = new Player($('#original'), $('.transcript.original'))
export const dubbed = new Player($('#dubbed'), $('.transcript.dubbed'))
const say = (language) => words[language]

let tutor = null // {key, tutorKey, lesson} of the lesson that this browser uploaded
let lesson = null // the lesson that the learner opened
let voice = null // the language that the learner hears

// ---------- Talking to the server ----------

async function call(address, { method = 'GET', body, tutorKey } = {}) {
  if (walkthrough) throw new Error('Live lessons are disabled in the walkthrough.')
  const headers = { 'X-Ustad': '1' }
  if (tutorKey) headers['X-Tutor-Key'] = tutorKey
  if (body && !(body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(body)
  }
  const response = await fetch(`/api/lessons${address}`, { method, headers, body })
  if (response.status === 401) location.reload()
  if (response.status === 204) return null
  const result = await response.json()
  if (!response.ok) throw new Error(result.error || 'Something went wrong. Please try again.')
  return result
}

/** Sends the upload, and tells how much of it has left the browser. */
function upload(body, onProgress) {
  if (walkthrough) throw new Error('Live lessons are disabled in the walkthrough.')
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest()
    request.open('POST', '/api/lessons')
    request.setRequestHeader('X-Ustad', '1')
    request.responseType = 'json'
    request.upload.onprogress = (event) => onProgress(event.loaded / event.total)
    request.addEventListener('load', () => { if (request.status === 401) location.reload() })
    request.onload = () => (request.status === 201 ? resolve(request.response) : reject(new Error(request.response?.error || 'The upload did not work. Please try again.')))
    request.onerror = () => reject(new Error('The connection was lost. Please try again.'))
    request.send(body)
  })
}

/** A list of steps. next() ticks the current one off and starts the one after it. */
function showSteps(panel, title, texts) {
  panel.hidden = false
  panel.replaceChildren()
  add(panel, 'h3', '', title)
  const list = add(panel, 'ol', 'doing')
  const items = texts.map((text) => {
    const item = add(list, 'li')
    add(item, 'span', '', text)
    return item
  })
  let current = -1
  const next = () => {
    items[current]?.classList.replace('now', 'done')
    items[++current]?.classList.add('now')
  }
  next()
  return {
    next,
    write: (text) => ($('span', items[current]).textContent = text),
    fail: (problem, button, action) => {
      list.remove()
      add(panel, 'p', 'failed', problem.message)
      addButton(panel, 'big', button, action)
    },
  }
}

// ---------- The tutor ----------

export function switchRole(role) {
  pointAt(null)
  original.pause()
  dubbed.pause()
  original.showTranscript(false)
  dubbed.showTranscript(false)
  speech?.pause()
  const learner = role === 'learner'
  $('#try').dataset.role = role
  $('#try').classList.toggle('entering', learner && !voice)
  $('#tutor-tab').setAttribute('aria-pressed', !learner)
  $('#learner-tab').setAttribute('aria-pressed', learner)
  $('#original h2').textContent = learner ? 'Original' : 'Tutor'
  if (learner && lesson && voice) showOriginal(lesson)
  if (learner && !lesson) $('#typed').value = ''
  if (!learner) {
    if (tutor?.lesson) showTutorLesson(tutor.lesson)
    else if (!$('#original').classList.contains('empty')) showUpload()
  }
}
$('#switch').onclick = $('#learner-tab').onclick = () => switchRole('learner')
$('#switch-back').onclick = $('#tutor-tab').onclick = () => switchRole('tutor')
$('#exit-lesson').onclick = closeLesson
$('#clone').onchange = () => {
  $('#permission').hidden = !$('#clone').checked
  $('#consent').required = $('#clone').checked
  $('#consent').checked = false
}
let selectedFile
export const bicycle = 'How to Fix a Bicycle Tyre Puncture'
const sample = new File([], bicycle + '.mp4')
function selectVideo(file, language = '') {
  $('#permission span').textContent = file === sample
    ? 'Use the authorized sample voice for this lesson.'
    : 'I’m the speaker or have permission to clone this voice with Sarvam.'
  $('#clone').checked = false
  $('#clone').onchange()
  $('#consent').checked = false
  selectedFile = file
  $('#selected-name').textContent = file.name
  $('#speaks').value = language
  $('#upload').hidden = true
  $('#source').hidden = false
  pointAt($('#speaks'))
}
$('#change-file').onclick = showUpload
$('#source').onsubmit = (event) => {
  event.preventDefault()
  if (!selectedFile) return
  if (walkthrough) return
  $('#source').hidden = true
  pointAt(null)
  $('#learner-tab').disabled = true
  teach(selectedFile, $('#speaks').value).finally(() => { $('#learner-tab').disabled = false })
  selectedFile = null
}
choose($('#speaks'), all, () => {})

$('#pick').onclick = () => $('#file').click()
$('#file').onchange = () => {
  const [file] = $('#file').files
  $('#file').value = ''
  if (file) selectVideo(file)
}
$('#sample').onclick = () => {
  const guided = isPlaying()
  selectVideo(sample, guided ? '' : 'en-IN')
}
$('#upload').ondragover = (event) => {
  event.preventDefault()
  $('#upload').classList.add('over')
}
$('#upload').ondragleave = () => $('#upload').classList.remove('over')
$('#upload').ondrop = (event) => {
  event.preventDefault()
  $('#upload').classList.remove('over')
  const [file] = event.dataTransfer.files
  if (file) selectVideo(file)
}

// The tour uses its pausable clock for each step and never contacts the upload API.
export async function previewUpload(rest) {
  if (!walkthrough) return
  $('#source').hidden = true
  const steps = showSteps($('#progress'), 'Preparing your lesson',
    ['Uploading the video', 'Transcribing English speech', 'Preparing the preview'])
  await rest(1900)
  steps.next()
  await rest(2100)
  steps.next()
  await rest(1700)
  tutor = { title: $('#lesson-title').value, key: null }
  showOriginal(preview)
  $('#share').hidden = $('#generate').hidden = false
  $('#share p').textContent = 'Create a key to share this lesson.'
  $('#generate').onclick = () => {
    if (preview.key) return
    tutor.key = preview.key = sampleKey()
    $('#generate').hidden = true
    $('#share p').textContent = 'Copy the key for your learner.'
    $('#key').replaceChildren()
    add($('#key'), 'span', 'masked-key', preview.key)
    add($('#key'), 'small', '', 'Copy')
    $('#key').hidden = false
  }
}

/** Uploads a video and shows the new lesson with its key. */
async function teach(file, language) {
  $('#upload').hidden = true
  const steps = showSteps($('#progress'), 'Making your lesson', ['Taking the sound out of the video', 'Uploading', 'Sarvam writes down every word'])
  try {
    const title = file === sample ? bicycle : file.name

    if (file === sample) {
      const response = await fetch('/demo/bicycle.mp4')
      if (!response.ok) throw new Error('The sample video could not be loaded.')
      file = new File([await response.blob()], sample.name, { type: 'video/mp4' })
    }
    const sound = await soundOf(file)
    if (sound.seconds > LONGEST + 0.05) {
      throw new Error('This video is too long. Please choose a shorter clip.')
    }
    steps.next()
    const body = new FormData()
    body.append('cloneVoice', $('#clone').checked)
    body.append('voiceConsent', $('#consent').checked)
    body.append('video', file)
    body.append('sound', sound.file, 'sound.wav')
    body.append('language', language)
    let sent = false
    const created = await upload(body, (part) => {
      if (part < 1) steps.write(`Uploading ${Math.round(part * 100)}%`)
      else if (!sent) {
        sent = true
        steps.write('Uploading')
        steps.next()
      }
    })
    tutor = { title, key: created.lesson.key, tutorKey: created.tutorKey }
    sessionStorage.tutor = JSON.stringify(tutor)
    showTutorLesson(created.lesson)
    pointAt($('#key'))
  } catch (problem) {
    steps.fail(problem, 'Try another video', showUpload)
  }
}

function caption(side, title) {
  const label = $(side + ' .video-caption')
  label.textContent = title || ''
  label.hidden = !title
  const screen = $(side + ' .screen')
  screen.querySelector('.bike-credit')?.remove()
  if (title === bicycle) {
    const link = add(screen, 'a', 'bike-credit')
    link.href = 'https://www.youtube.com/@decathlon_india/shorts'
    link.target = '_blank'
    link.rel = 'noopener noreferrer'
    link.innerHTML = '<svg viewBox="0 0 28 20" aria-hidden="true"><rect width="28" height="20" rx="5" fill="#f00"/><path d="M11 5.5v9l8-4.5z" fill="white"/></svg>'
    link.append('@decathlon_india')
  }
}

function showUpload() {
  selectedFile = null
  $('#source').hidden = true
  caption('#original', '')
  pointAt(null)
  tutor = null
  original.pause()
  original.showTranscript(false)
  $('#original').classList.add('empty')
  $('#language').textContent = ''
  $('#progress').hidden = $('#inbox').hidden = true
  $('#key').hidden = $('#another').hidden = $('#delete').hidden = $('#original .inbox').hidden = true
  $('#upload').hidden = false
  $('#share').hidden = true
  $('#last').hidden = !sessionStorage.tutor
}

/** Shows the original video on the left, for the tutor and also for a learner who has only the key. */
function showOriginal(opened) {
  caption('#original', tutor?.key === opened.key ? tutor.title : '')
  original.open(walkthrough ? '/demo/bicycle.mp4' : `/api/lessons/${opened.key}/video`, opened.seconds, opened.seconds / 4)
  original.read(opened.lines, opened.language)
  $('#language').textContent = languages[opened.language]
  $('#spoken').textContent = languages[opened.language]
  $('#original').classList.remove('empty')
  $('#upload').hidden = $('#progress').hidden = $('#inbox').hidden = true
}

function showTutorLesson(opened) {
  $('#share').hidden = false
  tutor.lesson = opened
  showOriginal(opened)
  $('#key').hidden = $('#another').hidden = $('#delete').hidden = false
  $('#last').hidden = true
  $('#key').replaceChildren(opened.key)
  add($('#key'), 'small', '', 'Copy')
  lookForQuestions()
}

$('#key').onclick = async () => {
  if (!walkthrough) {
    try { await navigator.clipboard.writeText(tutor.key) }
    catch { $('#key small').textContent = 'Select and copy manually'; return }
  }
  $('#key small').textContent = 'Copied'
  setTimeout(() => ($('#key small').textContent = 'Copy'), 2000)
  if (!lesson) {
    $('#typed').placeholder = 'Paste the key here'
    if ($('#try').dataset.role === 'tutor') pointAt($('#learner-tab'))
  }
}
$('#another').onclick = showUpload

const savedLesson = () => JSON.parse(sessionStorage.tutor || 'null')

// The page always starts empty. A tutor who comes back can open the lesson from before.
$('#last').onclick = async () => {
  const saved = savedLesson()
  try {
    const opened = await call(`/${saved.key}`)
    tutor = saved
    pointAt(null)
    showTutorLesson(opened)
  } catch (problem) {
    sessionStorage.removeItem('tutor')
    $('#last').hidden = true
    alert(problem.message)
  }
}
$('#delete').onclick = async () => {
  if (!confirm('Delete this lesson, its video and its questions? The key stops working. You cannot undo this.')) return
  try {
    await call(`/${tutor.key}`, { method: 'DELETE', tutorKey: tutor.tutorKey })
    if (lesson?.key === tutor.key) closeLesson()
    if (savedLesson()?.key === tutor.key) sessionStorage.removeItem('tutor')
    showUpload()
  } catch (problem) {
    alert(problem.message)
  }
}

// ---------- Questions that wait for the tutor ----------

const translations = {} // the questions in the tutor's language, by their id
let waiting = []

async function lookForQuestions() {
  if (walkthrough) return
  if (!tutor?.lesson) return
  try {
    const flagged = await call(`/${tutor.key}/flagged`, { tutorKey: tutor.tutorKey })
    waiting = flagged.filter((each) => !each.answer)
    const inbox = $('#original .inbox')
    inbox.hidden = waiting.length === 0 || !$('#inbox').hidden
    inbox.textContent = waiting.length === 1 ? '1 question for you' : `${waiting.length} questions for you`
  } catch {
    // No connection for a moment. The next look will tell.
  }
}

$('#original .inbox').onclick = async () => {
  const panel = $('#inbox')
  original.pause()
  $('#original .inbox').hidden = true // the open list takes its place
  panel.hidden = false
  panel.replaceChildren()
  add(panel, 'h3', '', 'Not in your video')
  add(panel, 'p', '', `Answer in ${nameOf(tutor.lesson.language)}. The learner gets it in their own language.`)
  for (const each of waiting) {
    const form = add(panel, 'form')
    const question = add(form, 'b', '', each.question)
    if (each.language !== tutor.lesson.language) {
      add(form, 'small', '', `Asked in ${nameOf(each.language)}: ${each.question}`)
      translations[each.id] ??= call(`/${tutor.key}/questions/${each.id}/translation`, { method: 'POST', body: {}, tutorKey: tutor.tutorKey })
      translations[each.id].then((translated) => (question.textContent = translated.text)).catch(() => delete translations[each.id])
    }
    const answer = add(form, 'textarea')
    answer.maxLength = 500
    answer.required = true
    answer.ariaLabel = 'Your answer'
    const send = add(form, 'button', 'big', 'Send the answer')
    form.onsubmit = async (event) => {
      event.preventDefault()
      send.disabled = true
      try {
        await call(`/${tutor.key}/questions/${each.id}/answer`, { method: 'POST', body: { text: answer.value }, tutorKey: tutor.tutorKey })
        form.replaceChildren()
        add(form, 'p', '', '✓ Sent to the learner')
        await lookForQuestions()
        lookForAnswers()
        if (!waiting.length) setTimeout(closeInbox, 1200)
      } catch (problem) {
        send.disabled = false
        send.textContent = problem.message
      }
    }
  }
  addButton(panel, 'quiet', 'Close', closeInbox)
}

function closeInbox() {
  $('#inbox').hidden = true
  lookForQuestions()
}

// ---------- The learner ----------

$('#enter').onsubmit = (event) => {
  event.preventDefault()
  openLesson($('#typed').value)
}

/** Checks the key. When it is right, the learner chooses a language. */
async function openLesson(key) {
  const button = $('#enter .big')
  button.disabled = true
  button.textContent = 'Checking the key…'
  $('#wrong').textContent = ''
  try {
    if (walkthrough && key.trim().toUpperCase() !== preview.key) throw new Error('Check your lesson key.')
    lesson = walkthrough ? preview : await call(`/${encodeURIComponent(key.trim())}`)
    pointAt(null)
    $('#exit-lesson').hidden = false
    $('#enter').hidden = true
    $('#languages h3').textContent = '✓ The key is right. Choose your language'
    $('#languages').hidden = false
  } catch (problem) {
    $('#wrong').textContent = problem.message
    $('#typed').focus()
  } finally {
    button.disabled = false
    button.textContent = 'Open the lesson'
  }
}

function closeLesson() {
  caption('#dubbed', '')
  lesson = voice = null
  $('#exit-lesson').hidden = true
  $('#try').classList.toggle('entering', $('#try').dataset.role === 'learner')
  dubbed.pause()
  dubbed.showTranscript(false)
  clearQuestions()
  $('#dubbed').classList.add('empty')
  $('.ask').classList.add('closed')
  $('#languages').hidden = $('#making').hidden = $('#voice').hidden = $('#kind').hidden = true
  $('#learner').hidden = $('#enter').hidden = false
  $('#typed').value = ''
  pointAt(null)
}

for (const code of all) addButton($('#languages div'), '', languages[code], () => hearIn(code))
choose($('#voice'), all, (code) => hearIn(code))
choose($('#reading'), all, readIn)
choose($('#asking'), all, askIn)

// The saved narration begins at the first frame.
export const bikeSteps = [
  { start: 0, code: 'hi-IN', text: 'टायर पंचर हो गया? आइए इसे तीस सेकंड में ठीक करें।' },
  { start: 4.2, code: 'hi-IN', text: 'आपको चाहिए लीवर, सॉल्यूशन, सैंडपेपर और एक पैच।' },
  { start: 10.35, code: 'hi-IN', text: 'पहले लीवर से टायर खोलें।' },
]

export function showBikeStep(step) {
  $('#voice').value = $('#reading').value = step.code
  const subtitle = $('#bike-subtitle')
  subtitle.hidden = false
  subtitle.lang = step.code
  subtitle.textContent = step.text
}

/** Gets the lesson in one language. The first time, Sarvam translates it and makes the voice. */
async function hearIn(code) {
  const opened = lesson
  const place = voice ? dubbed.sound.currentTime : 0
  dubbed.pause()
  $('#languages').hidden = true
  if (walkthrough) {
    dubbed.open('/demo/bicycle.mp4', opened.seconds)
    caption('#dubbed', bicycle)
    dubbed.speak('/demo/bike-show.m4a')
    dubbed.read(bikeSteps, 'mul')
    dubbed.go(0)
    voice = code
    showBikeStep(bikeSteps[0])
    $('#voice').hidden = $('#kind').hidden = false
    $('#kind').textContent = 'AI-cloned voice'
    $('#learner').hidden = $('#making').hidden = true
    $('#dubbed').classList.remove('empty')
    $('.ask').classList.remove('closed')
    switchRole('learner')
    setLanguage('hi-IN', [preview.question])
    return
  }
  const same = code === opened.language
  const steps = showSteps($('#making'), nameOf(code), same ? ['Opening the original'] : [`Sarvam translates into ${nameOf(code)}`, `Sarvam speaks ${nameOf(code)}`])
  try {
    await call(`/${opened.key}/voices/${code}/words`, { method: 'POST' })
    if (!same) steps.next()
    const lines = await call(`/${opened.key}/voices/${code}/sound`, { method: 'POST' })
    if (lesson !== opened) return
    if (!voice) dubbed.open(`/api/lessons/${opened.key}/video`, opened.seconds)
    caption('#dubbed', tutor?.key === opened.key ? tutor.title : '')
    voice = code
    dubbed.speak(same ? null : `/api/lessons/${opened.key}/voices/${code}/sound`)
    dubbed.read(lines, code)
    dubbed.go(place >= opened.seconds - 0.5 ? 0 : place)
    $('#voice').value = $('#reading').value = code
    $('#voice').hidden = $('#kind').hidden = false
    $('#kind').textContent = same ? 'Original' : opened.cloned ? 'AI-cloned voice' : 'AI voice'
    $('#learner').hidden = $('#making').hidden = true
    $('#dubbed').classList.remove('empty')
    $('.ask').classList.remove('closed')
    if ($('#try').dataset.role === 'learner') {
      switchRole('learner')
      dubbed.play()
    }
    askIn(code)
  } catch (problem) {
    steps.fail(problem, 'Choose a language', () => {
      $('#making').hidden = true
      $('#languages').hidden = false
    })
  }
}

/** Changes the language of the questions, and gets sample questions about the terms in the video. */
async function askIn(code) {
  setLanguage(code)
  const opened = lesson
  const samples = await call(`/${opened.key}/suggestions/${code}`, { method: 'POST' }).catch(() => [])
  if (lesson === opened && $('#asking').value === code) suggest(samples)
}

/** The transcript can be in another language than the voice. */
async function readIn(code) {
  const lines = await call(`/${lesson.key}/voices/${code}/words`, { method: 'POST' })
  // The times of the voice that plays now, with the words of the other language.
  dubbed.read(lines.map((line, i) => ({ start: dubbed.lines[i].start, text: line.text })), code)
}

startQuestions({
  words,
  send: (question, clip, code) => walkthrough
    ? { question, covered: question === preview.question, answer: preview.answer,
        audio: '/demo/bike4-hi.m4a', quote: preview.lines[6].text, at: preview.lines[6].start }
    : sendTo(`/api/lessons/${lesson.key}/questions`, question, clip, code),
  listen: id => `/api/lessons/${lesson.key}/questions/${id}/listen`,
  covered: showReply,
  tutor: askTutor,
  original: () => ({ lines: lesson.lines.map((line) => line.text), language: lesson.language }),
  ai: async (result) => walkthrough ? { answer: preview.estimate, audio: '/demo/ai-hi.m4a' } : call(`/${lesson.key}/questions/${result.id}/ai`, { method: 'POST' }),
  picked: (item) => {
    if (!item.answer) return ask(item.text)
    const box = openBox(item)
    add(box, 'p', 'reply')
    const words = say(item.language)
    if (item.answer.waiting) showWaiting(box, words)
    else if (item.answer.byAi) showAiAnswer(box, item.answer, words, item)
    else if (item.answer.covered) showReply(box, item.answer, words)
    else offer(box, item.answer, words, item, item.language)
  },
  keep: true,
})

function showReply(box, result, language) {
  if (!result.byTutor) return showAnswer(box, result, language, dubbed, lesson.language)
  $('.reply', box).textContent = result.answer
  listenButton(box, result)
  add(box, 'span', 'from', language.byTutor)
}

/** Sends a question without an answer to the tutor. This box then waits for the answer. */
async function askTutor(box, result, language, item) {
  try {
    item.answer = { ...result, ...(await call(`/${lesson.key}/questions/${result.id}/tutor`, { method: 'POST' })) }
    mark(item, 'unanswered')
    showWaiting(box, language)
    fly(result.question, $('#answer'), $('#tutor-tab')).then(lookForQuestions)
  } catch (problem) {
    add(box, 'p', 'asked', problem.message)
  }
}

function showWaiting(box, language) {
  $('#answer').classList.add('flagged')
  $('.reply', box).textContent = `${language.flag}: ${language.flagged}`
  const steps = add(box, 'ol', 'steps')
  for (const text of [language.step1, language.step2, language.step3]) add(add(steps, 'li'), 'span', '', text)
}

/** Looks whether the tutor has answered in the meantime. */
async function lookForAnswers() {
  if (walkthrough) return
  if (!lesson) return
  for (const item of openQuestions()) {
    const result = await call(`/${lesson.key}/questions/${item.answer.id}`).catch(() => null)
    if (!result?.byTutor) continue
    item.answer = result
    mark(item, 'answered')
    const box = openBox(item)
    add(box, 'p', 'reply')
    showReply(box, result, say(item.language))
  }
}

// ---------- Where to look next ----------

let glow = null

function pointAt(element) {
  glow?.remove()
  glow = element && !isPlaying() ? makeGlow() : null
  glow?.to(element)
}

setLanguage('en-IN')
startPlayers()
closeLesson()
showUpload()
switchRole('tutor')
if (!walkthrough) setInterval(() => {
  if (document.hidden) return
  lookForQuestions()
  lookForAnswers()
}, LOOK_AGAIN)

// The address can carry a key: /try.html#K7M4-92QX-T8WD opens that lesson for a learner.
const wanted = decodeURIComponent(location.hash.slice(1))
if (wanted && !['tutor','demo'].includes(wanted)) switchRole('learner')
if (wanted && !['tutor', 'learner', 'demo'].includes(wanted)) {
  $('#typed').value = wanted
  openLesson(wanted)
} else if (wanted !== 'demo') {
  pointAt(null) // with #demo, try-show.js takes over
}
