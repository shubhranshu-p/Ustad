// The intro: the problem, the solution, and then the demo that shows it working. intro.mp4 has the pictures and all the sound: the original voice, two translated voices and the music.
// The words on top follow the clock of that video, so they always match what you hear.
import { startShow, stopShow } from '/show.js'

const root = document.querySelector('#intro')
const demo = document.querySelector('#demo')
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches
const soft = 'cubic-bezier(.2, .7, .2, 1)'

/** The same sentence in three languages. The numbers say when each word starts, in seconds. */
const speeches = [
  {
    label: 'Hindi · Original', lang: 'hi', from: 0.35, voice: 0.7, until: 4.75,
    words: 'उसके बाद पैन में 10 एमएल घी डाल के 4-4 मिनट दोनों साइड कुक करना है।'.split(' '),
    times: [0, 0.25, 0.54, 0.79, 0.86, 1.09, 1.37, 1.58, 1.81, 1.93, 2.38, 2.67, 2.99, 3.25, 3.46, 3.77],
  },
  {
    label: 'English · Ustad', lang: 'en', from: 4.75, voice: 4.95, until: 8.45,
    words: 'After that, put 10 ml of ghee in a pan and cook it for 4 minutes on each side.'.split(' '),
    times: [0, 0.22, 0.61, 0.74, 0.92, 1.29, 1.39, 1.57, 1.64, 1.69, 2.19, 2.3, 2.45, 2.5, 2.59, 2.78, 3.0, 3.07, 3.2],
  },
  {
    label: 'Odia · Ustad', lang: 'or', from: 8.45, voice: 8.65, until: 11.7,
    words: 'ତାପରେ ପ୍ୟାନ୍‌ରେ 10 ଏମଏଲ ଘିଅ ପକେଇ ଦୁଇ ପଟ ଚାରି ଚାରି ମିନିଟ ରାନ୍ଧନ୍ତୁ।'.split(' '),
    times: [0, 0.28, 0.56, 0.75, 1.02, 1.19, 1.45, 1.63, 1.81, 2.0, 2.2, 2.4],
  },
]
const names = ['हिन्दी', 'English', 'ଓଡ଼ିଆ', 'தமிழ்', 'తెలుగు', 'বাংলা', 'मराठी', 'ગુજરાતી', 'ಕನ್ನಡ', 'മലയാളം', 'ਪੰਜਾਬੀ']
const lead = 6.2 // the problem comes first. All other times count from the end of it, so its own times are below zero.
const end = 32.4
const introSpeed = 0.8

let film
let moves = []
let frame

function add(parent, tag, className = '', text = '') {
  const element = document.createElement(tag)
  if (className) element.className = className
  element.textContent = text
  parent.append(element)
  return element
}

/** Prepares a movement that starts at a moment after the lead, in seconds. follow() then moves it along. */
function move(element, at, length, from, to = { opacity: 1, transform: 'none' }) {
  const each = element.animate([from, to], { delay: (at + lead) * 1000, duration: length * 1000, easing: soft, fill: 'both' })
  each.pause()
  moves.push(each)
}

const rise = (element, at) => move(element, at, 0.6, { opacity: 0, transform: 'translateY(.35em)' })
const leave = (element, at) => {
  const each = element.animate([{ visibility: 'visible' }, { visibility: 'hidden' }], { delay: (at + lead) * 1000, duration: 1, fill: 'forwards' })
  each.pause()
  moves.push(each)
}

/** The screen with the name. It opens the intro and closes it. */
function card(text, main, mainAction, other, otherAction) {
  const box = add(root, 'section', 'card')
  const parts = [add(box, 'div', 'wordmark', 'Ustad'), add(box, 'p', '', text), add(box, 'nav')]
  const button = add(parts[2], 'button', 'main')
  button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 2l17 10L5 22z"/></svg>'
  button.append(main)
  button.onclick = mainAction
  if (other) add(parts[2], 'button', 'other', other).onclick = otherAction
  const direct = add(parts[2], 'button', 'other direct', 'Try it yourself')
  direct.onclick = () => location.assign('/try.html')
  return { box, parts, button }
}

function start() {
  stopShow()
  root.hidden = false
  root.replaceChildren()
  demo.inert = true
  document.body.style.overflow = 'hidden'
  for (const each of document.querySelectorAll('#demo video')) each.pause()
  film = document.createElement('video')
  film.src = '/demo/intro.mp4'
  film.preload = 'auto'
  film.playsInline = true
  const { box } = card('Watch in your language. Ask as you learn.', 'Play the intro', play, 'Go to the demo', open)
  box.classList.add('welcome')
}

function play() {
  cancelAnimationFrame(frame)
  build()
  film.playbackRate = introSpeed
  film.preservesPitch = true
  film.currentTime = 0
  film.play().catch(() => {}) // Skip can stop it before it starts
  frame = requestAnimationFrame(follow)
}

function build() {
  root.replaceChildren(film)
  moves = []
  add(root, 'div', 'shade')

  const problem = add(root, 'div', 'speech problem')
  add(problem, 'small', '', 'Ustad')
  rise(add(problem, 'p', '', 'You want to try this recipe.'), -5.9)
  rise(add(problem, 'p', '', 'You don’t speak the language.'), -4.4)
  rise(add(problem, 'p', '', 'How much ghee did he say?'), -2.5)
  leave(problem, -0.05)

  const credit = add(root, 'aside', 'video-credit')
  credit.innerHTML = '<svg viewBox="0 0 28 20" role="img" aria-label="YouTube"><rect width="28" height="20" rx="5" fill="#ff0000"/><path d="M11 5.5v9l8-4.5z" fill="#fff"/></svg>'
  credit.append('@dhanushamin8420')
  move(credit, -0.4, 0.4, { opacity: 1 }, { opacity: 0 })
  leave(credit, 0)

  for (const { label, lang, from, voice, until, words, times } of speeches) {
    const box = add(root, 'div', 'speech')
    move(box, from - 0.05, 0.15, { opacity: 0 }, { opacity: 1 })
    rise(add(box, 'small', '', label), from)
    const line = add(box, 'p')
    line.lang = lang
    rise(line, from)
    words.forEach((word, i) => {
      const part = add(line, 'span', '', word)
      const at = voice + times[i]
      move(part, at - 0.08, 0.12, { opacity: 0.48 }, { opacity: 1 })
      move(part, at, 0.45, { color: '#ffcb5b' }, { color: '#fff' })
    })
    leave(box, until)
  }
  for (const at of [4.55, 8.25]) {
    const sweep = add(root, 'div', 'sweep')
    move(sweep, at, 0.55, { transform: 'translateX(-10px)' }, { transform: 'translateX(107vw)' })
  }

  const columns = add(root, 'div', 'columns')
  move(columns, 11.7, 0.3, { opacity: 0 }, { opacity: 1 })
  names.forEach((name, i) => move(add(columns, 'div', '', name), 11.9 + i * 0.22, 0.7, { opacity: 0, transform: 'translateY(12%)' }))
  const headline = add(root, 'div', 'headline')
  rise(add(headline, 'div', '', 'One video.'), 12.1)
  rise(add(headline, 'div', '', 'Eleven languages.'), 13.1)

  const answers = add(root, 'div', 'answers')
  move(answers, 15.6, 0.7, { transform: 'translateY(100%)' }, { transform: 'none' })

  // Three questions that the video answers.
  const answered = [
    { from: 16.0, until: 19.0, question: 'How much ghee?', answer: '10 ml.', at: 14 },
    { from: 19.05, until: 21.9, question: 'How long in the fridge?', answer: '2 minutes.', at: 10 },
    { from: 21.95, until: 24.8, question: 'How much chilli powder?', answer: 'Half a spoon.', at: 5 },
  ]
  for (const { from, until, question, answer, at } of answered) {
    const box = add(answers, 'div', 'exchange full')
    const shot = add(box, 'figure', 'source-shot')
    const still = add(shot, 'video')
    still.muted = still.playsInline = true
    still.preload = 'auto'
    still.src = '/demo/chicken.mp4#t=' + at
    add(shot, 'figcaption', '', '0:' + String(at).padStart(2, '0'))
    move(shot, from, 0.45, { opacity: 0, transform: calm ? 'none' : 'translateX(8%)' })
    if (!calm) move(still, from, until - from, { transform: 'scale(1)' }, { transform: 'scale(1.07)' })
    box.style.setProperty('--at', `${(at / 27) * 100}%`)
    rise(add(box, 'q', '', question), from)
    rise(add(box, 'strong', '', answer), from + 0.7)
    const track = add(box, 'div', 'track')
    move(track, from + 0.6, 0.4, { opacity: 0 }, { opacity: 1 })
    move(add(track, 'i'), from + 0.7, 0.6, { transform: 'scaleX(0)' }, { transform: 'none' })
    move(add(track, 'b'), from + 1.1, 0.3, { transform: 'scale(0)' }, { transform: 'none' })
    rise(add(box, 'p', '', 'Jump to the answer in the video.'), from + 1.0)
    leave(box, until)
  }
  // One that it does not answer. This stays longer, so people can read what happens to it.
  const none = add(answers, 'div', 'exchange none full')
  move(none, 24.7, 0.25, { opacity: 0 }, { opacity: 1 })
  rise(add(none, 'q', '', 'How much protein?'), 24.85)
  rise(add(none, 'strong', '', 'The cook didn’t say.'), 25.7)
  const steps = add(none, 'ol')
  rise(add(steps, 'li', '', 'Ask the cook directly.'), 26.7)
  rise(add(steps, 'li', '', 'Or ask Sarvam AI for an estimate.'), 27.8)
  rise(add(steps, 'li', '', 'You get the answer in your language.'), 28.9)

  // Carry the closing notes of the recipe into the new full-frame teaser.
  const teaser = new Audio('/demo/teaser.m4a')
  teaser.preload = 'auto'
  const stage = add(root, 'section', 'teaser')
  move(stage, end, 0.55, { opacity: 0 }, { opacity: 1 })
  const title = add(stage, 'h2', '', 'What new skill would you like to learn?')
  const wave = add(stage, 'div', 'teaser-wave')
  wave.setAttribute('aria-hidden', 'true')
  const bars = Array.from({ length: 72 }, () => add(wave, 'i'))
  const detail = add(stage, 'div', 'teaser-detail')
  const transcript = add(stage, 'div', 'teaser-quote')
  transcript.lang = 'hi'
  const words = 'पहले टायर खोलो, फिर छेद ढूँढो, फिर पैच लगाओ।'.split(' ').map(word => add(transcript, 'span', '', word + ' '))
  const strip = add(stage, 'div', 'teaser-languages')
  for (const [code, label] of [['hi','Hindi'], ['ta','Tamil'], ['bn','Bengali'], ['or','Odia'], ['te','Telugu'], ['en','English']]) {
    add(strip, 'span', '', label).dataset.code = code
  }
  const skip = add(root, 'button', '', 'Skip')
  skip.id = 'skip'
  skip.onclick = open
  let scene = -1
  function sceneAt(i, heading, items, lang = 'en') {
    if (scene === i) return
    scene = i
    title.textContent = heading
    stage.dataset.scene = i
    stage.classList.toggle('steps-view', i >= 1 && i <= 3)
    for (const label of strip.children) label.classList.toggle('current', label.dataset.code === lang)
    detail.replaceChildren()
    detail.lang = lang
    for (const text of items) add(detail, 'span', '', text)
    if (!calm) detail.animate([{ opacity: 0, transform: 'translateY(12px)' }, { opacity: 1, transform: 'none' }], { duration: 320 })
  }
  function finish() {
    cancelAnimationFrame(frame)
    film.onended = film.onerror = null
    root.replaceChildren()
    const last = card('Teach in your language. Learn in yours.', 'See the demo', open)
    last.box.classList.add('welcome')
  }
  function drawTeaser() {
    const t = film.currentTime
    if (t >= 12.4) sceneAt(4, 'Need more detail?', ['Ask the tutor.', 'Or ask Sarvam AI.'])
    else if (t >= 9.4) sceneAt(3, 'Learn in your language.', ['Remove the tyre', 'Find the hole', 'Apply the patch'])
    else if (t >= 6.5) sceneAt(2, 'Learn in your language.', ['ଟାୟାର ଖୋଲନ୍ତୁ', 'କଣା ଖୋଜନ୍ତୁ', 'ପ୍ୟାଚ୍ ଲଗାନ୍ତୁ'], 'or')
    else if (t >= 3.6) sceneAt(1, 'One lesson. Eleven languages.', ['टायर खोलें', 'छेद ढूँढें', 'पैच लगाएँ'], 'hi')
    else sceneAt(0, 'How to fix a flat tyre', ['A tutor uploads a video in their own voice.'])
    if (scene === 0) {
      const current = Math.min(words.length - 1, Math.floor(t / 0.36))
      words.forEach((word, i) => word.classList.toggle('spoken', i <= current || calm))
    }
    if (!calm) bars.forEach((bar, i) => {
      const pulse = Math.sin(i * 0.23 - t * 4) * Math.cos(i * 0.13 + t * 3)
      bar.style.transform = 'scaleY(' + (0.08 + Math.abs(pulse) * Math.sin(Math.PI * i / bars.length)) + ')'
    })
    frame = requestAnimationFrame(drawTeaser)
  }
  film.onended = () => {
    cancelAnimationFrame(frame)
    film.onended = film.onerror = finish
    film.hidden = true
    film.src = teaser.src
    film.volume = 1
    film.playbackRate = 1
    film.play().catch(finish)
    drawTeaser()
  }
}

/** Before every screen refresh, moves everything to where the film is. */
function follow() {
  if (root.hidden || !film.isConnected) return
  const time = film.currentTime
  const hindi = speeches[0]
  const speed = time >= lead + hindi.from && time < lead + hindi.until ? 1 : introSpeed
  if (film.playbackRate !== speed) film.playbackRate = speed
  for (const each of moves) each.currentTime = time * 1000
  // Let the closing question breathe for two seconds, then cut to the repair lesson.
  const cut = lead + end + 2.1
  if (time >= cut) {
    film.onended()
    return
  }
  if (time > cut - .35) film.volume = Math.min(1, (cut - time) / .35)
  frame = requestAnimationFrame(follow)
}

function open() {
  cancelAnimationFrame(frame)
  film.onended = film.onerror = null
  film.pause()
  document.body.style.overflow = ''
  scrollTo(0, 0)
  const away = root.animate([{ transform: 'none' }, { transform: 'translateY(-100%)' }], { duration: calm ? 1 : 700, easing: 'cubic-bezier(.7, 0, .2, 1)' })
  away.onfinish = () => {
    root.hidden = true
    root.replaceChildren()
    demo.inert = false
    startShow()
  }
}

document.querySelector('#replay').onclick = start
if (location.hash === '#demo') root.hidden = true
else start()
