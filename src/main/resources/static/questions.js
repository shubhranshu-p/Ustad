// The question box: a numbered list on the left, and an answer that opens next to its question.
// The demo page and the try page both use this. They only differ in where the questions come from.
import { cue } from '/cues.js'
import { $, add, addButton, clock } from '/common.js'
import { players } from '/player.js'
import { record } from '/voice.js'
import { showAiPopup } from '/ai-popup.js'

export let speech = null // the spoken answer that played last

const audioCache = new Map()
export function preloadAnswers(...files) {
  for (const file of files) {
    const sound = new Audio(file)
    sound.preload = 'auto'
    audioCache.set(file, sound)
  }
}

export function listenButton(box, result) {
  const file = result.audio
  const endpoint = result.id && page.listen?.(result.id)
  const cacheKey = endpoint + '#' + result.answer
  if (!file && !endpoint && !result.speechFile && !result.speech) return
  const label = '▶  Listen'
  const button = addButton(box, 'listen', label, async () => {
    button.disabled = true
    try {
      let sound = result.speechFile || audioCache.get(file || cacheKey)
      if (!sound && !file && !result.speech) {
        button.textContent = 'Loading…'
        const response = await fetch(endpoint, {method: 'POST', headers: {'X-Ustad':'1'}})
        if (response.status === 401) location.reload()
        if (!response.ok) throw new Error('Audio unavailable')
        sound = new Audio(URL.createObjectURL(await response.blob()))
        audioCache.set(cacheKey, sound)
        if (!button.isConnected) return
      }
      if (sound && speech === sound && !sound.paused) sound.pause()
      else {
        if (sound && speech !== sound) sound.currentTime = 0
        speakAnswer(result.speech, sound || file)
      }
    } catch {
      button.textContent = 'Retry audio'
    } finally {
      button.disabled = false
    }
  })
  const audio = result.speechFile || audioCache.get(file || cacheKey)
  if (audio && !audio.paused) button.textContent = 'Ⅱ  Pause'
}

let page // what the page gave to startQuestions
let items = [] // the questions in the list: {text, result}. "result" is answered, unanswered, byAi or nothing.
let place = -1 // the question that the answer box points to, or -1 for none
let language = 'en-IN'

/**
 * words    the words of this box in every language, from words.json
 * send     asks the server: (question, clip, language) => {question, covered, answer, quote, at, speech}
 * covered  shows an answer: (box, result, say)
 * picked   what a click on a question in the list does: (item)
 * keep     true when every new question joins the list
 * tutor    the learner chose the tutor for a question without an answer: (box, result, say, item)
 * ai       asks Sarvam's AI model instead: (result, language) => {answer}
 * original gives {lines, language} of the original video, which the AI popup shows
 */
export function startQuestions(options) {
  page = options
  $('#ask').onsubmit = (event) => {
    event.preventDefault()
    const question = $('#question').value.trim()
    if (question) ask(question)
  }
  $('#mic').onclick = useMicrophone
  new ResizeObserver(settle).observe($('#answer'))
}

/** Changes the language of the box. "suggestions" replaces the list, and keeps the marks. */
export function setLanguage(code, suggestions = null) {
  language = code
  const say = page.words[code]
  $('#asking').value = code
  $('.ask').lang = code
  $('#heading').lang = 'en'
  $('#heading').textContent = page.words['en-IN'].heading
  $('#question').placeholder = $('#question').ariaLabel = say.placeholder
  $('#ask [type=submit]').textContent = say.button
  $('#mic').title = $('#mic').ariaLabel = say.voice
  if (suggestions) {
    items = suggestions.map((text, i) => ({ text, result: items[i]?.result }))
    $('#ideas').replaceChildren()
    items.forEach(addToList)
    close()
  }
}

export function clearQuestions() {
  items = []
  $('#ideas').replaceChildren()
  close()
}

function close() {
  $('#answer').hidden = true
  place = -1
}

function addToList(item) {
  item.button = addButton($('#ideas'), '', '', () => page.picked(item))
  add(item.button, 'b', '', items.indexOf(item) + 1)
  add(item.button, 'span', '', item.text)
  add(item.button, 'i')
  mark(item, item.result)
}

/** Shows on a question in the list whether it was answered or flagged. */
export function mark(item, result) {
  item.result = result
  $('i', item.button).textContent = { answered: '✓', unanswered: '⚑', byAi: 'AI' }[result] ?? ''
  item.button.classList.toggle('unanswered', result === 'unanswered')
}

/** Finds a question in the list, also when it was spoken. */
function find(question) {
  const plain = (text) => text.toLowerCase().replace(/[\s\p{P}]/gu, '')
  return items.find((item) => plain(item.text) === plain(question))
}

/** Opens an empty answer box that grows out of its question, or out of the text field. */
export function openBox(item = null) {
  const box = $('#answer')
  box.hidden = false
  box.lang = language
  box.className = ''
  $('.inside', box).replaceChildren()
  pointTo(item)
  return $('.inside', box)
}

function pointTo(item) {
  place = items.indexOf(item)
  const box = $('#answer')
  box.classList.toggle('typed', place < 0)
  items.forEach((each) => each.button.classList.toggle('open', each === item))
  settle()
  box.animate([{ opacity: 0, transform: 'scale(.7)' }, { opacity: 1, transform: 'none' }], { duration: 320, easing: 'cubic-bezier(.2, .9, .3, 1.1)' })
}

/** Puts the box next to its question, but never above or below the list. */
function settle() {
  const box = $('#answer')
  if (box.hidden) return
  const idea = items[place]?.button
  const middle = idea ? idea.offsetTop + idea.offsetHeight / 2 : 0
  const lowest = Math.max(0, $('#ideas').offsetHeight - box.offsetHeight)
  const top = idea ? Math.min(Math.max(0, middle - 34), lowest) : 0
  box.style.setProperty('--top', `${top}px`)
  box.style.setProperty('--point', `${middle - top}px`)
}

/** Asks a typed question, or a recorded one. A recorded question also gets a spoken answer. */
export async function ask(question, clip = null) {
  const button = $('#ask [type=submit]')
  if (button.disabled) return
  speech?.pause()
  button.disabled = true
  $('#question').value = ''

  const say = page.words[language]
  let item = clip ? null : join(question)
  const box = openBox(item)
  const asked = add(box, 'p', 'asked', item ? '' : question)
  asked.hidden = Boolean(item)
  const reply = add(box, 'p', 'reply', say.checking)
  try {
    const result = await page.send(question, clip, language)
    if (result.speech) result.speechFile = new Audio(URL.createObjectURL(new Blob([Uint8Array.from(atob(result.speech), c => c.charCodeAt(0))], {type:'audio/mpeg'})))
    if (!result.question) {
      reply.textContent = say.unheard
      return
    }
    if (clip) {
      item = join(result.question)
      asked.textContent = result.question
      asked.hidden = Boolean(item) && !$('#demo')
      if (item) pointTo(item)
    }
    if (item) {
      item.answer = result
      item.language = language
      mark(item, result.covered ? 'answered' : 'unanswered')
    }
    if (result.covered) {
      page.covered(box, result, say)
      if (result.speech || result.speechFile) speakAnswer(result.speech, result.speechFile)
    } else offer(box, result, say, item, language)
  } catch (problem) {
    reply.textContent = say.failed
    add(box, 'p', 'asked', problem.message)
  } finally {
    button.disabled = false
  }
}

/** The place of a question in the list. On the try page, a new question gets a new place. */
function join(question) {
  let item = find(question)
  if (!item && page.keep) {
    item = { text: question }
    items.push(item)
    addToList(item)
  }
  return item ?? null
}

/** Questions in the list that still wait for an answer. */
export const openQuestions = () => items.filter((item) => item.answer?.waiting)

/** The video has no answer, so the learner chooses who answers: the tutor, or Sarvam's AI model. */
export function offer(box, result, say, item, code) {
  if (document.body.classList.contains('tour-running')) cue(0)
  $('#answer').classList.add('flagged', 'flash')
  $('.reply', box).textContent = `${say.flag}: ${say.flagged}`
  const choices = add(box, 'nav', 'choices')
  addButton(choices, 'ask-tutor', say.askTutor, () => {
    choices.remove()
    page.tutor(box, result, say, item)
  })
  const ai = addButton(choices, 'ask-ai', say.askAi, async () => {
    ai.disabled = true
    const answering = page.ai(result, code)
    const shown = showAiPopup({ transcript: page.original(), question: result.question, reply: answering, say, code, listenButton })
    try {
      const reply = await answering
      await shown
      if (!box.contains(choices)) return // another question was asked in the meantime
      if (item) {
        item.answer = { ...result, ...reply }
        mark(item, 'byAi')
      }
      showAiAnswer(openBox(item), { ...result, ...reply }, say, item)
    } catch {
      ai.disabled = false // the popup shows the problem
    }
  })
}

/** An answer from Sarvam's AI model. It says so, and the learner can still ask the tutor. */
export function showAiAnswer(box, result, say, item) {
  if (!$('.reply', box)) add(box, 'p', 'reply')
  $('#answer').classList.add('ai')
  $('.reply', box).textContent = result.answer
  listenButton(box, result)
  add(box, 'span', 'from', say.byAi)
  const tutor = addButton(box, 'source', '', () => {
    const next = openBox(item)
    add(next, 'p', 'reply')
    $('#answer').classList.add('flagged')
    $('.reply', next).textContent = `${say.flag}: ${say.flagged}`
    page.tutor(next, result, say, item)
  })
  add(tutor, 'b', '', say.askTutor)
}

/** Puts sample questions in the list, and keeps the ones that were asked. */
export function suggest(texts) {
  const asked = items.filter((item) => item.result)
  const known = new Set(asked.map((item) => item.text))
  items = [...asked, ...texts.filter((text) => !known.has(text)).map((text) => ({ text }))]
  $('#ideas').replaceChildren()
  items.forEach(addToList)
  close()
}

/** The usual look of an answer, with a link to its moment in the video. */
export function showAnswer(box, result, say, player, quoteLanguage) {
  $('.reply', box).textContent = result.answer
  listenButton(box, result)
  const source = addButton(box, 'source', '', () => {
    player.go(result.at)
    player.play()
  })
  add(source, 'b', '', say.at.replace('{time}', clock(result.at)))
  add(source, 'span', '', result.quote).lang = quoteLanguage
}

/** Plays the answer to a spoken question. It comes as base64, which is sound written as plain text. */
function speakAnswer(base64, file) {
  for (const player of players) player.pause()
  if (!file) {
    const bytes = Uint8Array.from(atob(base64), (letter) => letter.charCodeAt(0))
    file = URL.createObjectURL(new Blob([bytes], { type: 'audio/mpeg' }))
  }
  speech?.pause()
  speech = file instanceof HTMLAudioElement ? file : new Audio(file)
  speech.onplay = () => document.querySelectorAll('.listen').forEach(b => b.textContent = 'Ⅱ  Pause')
  speech.onpause = () => document.querySelectorAll('.listen').forEach(b => b.textContent = '▶  Listen')
  if (speech.ended) speech.currentTime = 0
  if (!document.body.classList.contains('tour-paused')) speech.play().catch(() => {})
}

/** Sends a question to the server and gives its reply. Only used in live lessons. */
export async function sendTo(address, question, clip, code) {
  let options
  if (clip) {
    const body = new FormData()
    body.append('clip', clip)
    body.append('language', code)
    options = { method: 'POST', body }
  } else {
    options = { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ question, language: code }) }
  }
  options.headers = { ...options.headers, 'X-Ustad': '1' }
  const response = await fetch(address + (clip ? '/voice' : ''), options)
  if (response.status === 401) location.reload()
  const result = await response.json()
  if (!response.ok) throw new Error(result.error)
  return result
}

// ---------- Asking by voice ----------

let recording = null

/** Shows that the microphone is on, or off again. */
export function showListening(on) {
  $('#mic').classList.toggle('live', on)
  $('#question').value = ''
  $('#question').placeholder = page.words[language][on ? 'listening' : 'placeholder']
}

async function useMicrophone() {
  if (recording) return recording.stop()
  if ($('#ask [type=submit]').disabled) return
  for (const player of players) player.pause()
  let quietest = 1
  let spoke = false
  let quietSince = 0
  // Draws the voice around the button, and stops by itself 1.6 seconds after the person stops talking.
  const hear = (levels) => {
    const level = levels.reduce((sum, each) => sum + each, 0) / levels.length
    quietest = Math.min(quietest, level)
    $('#mic').style.setProperty('--level', Math.min(1, level * 2))
    if (level > quietest + 0.12) {
      spoke = true
      quietSince = 0
    } else if (spoke) {
      quietSince ||= Date.now()
      if (Date.now() - quietSince > 1600) recording?.stop()
    }
  }
  try {
    recording = await record(hear, 15)
    showListening(true)
    const clip = await recording.done
    recording = null
    showListening(false)
    await ask('…', clip)
  } catch (problem) {
    add(openBox(), 'p', 'asked', problem.message)
  } finally {
    recording = null
    showListening(false)
  }
}
