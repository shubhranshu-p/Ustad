// Plays a demo by itself on the real page: a glowing frame shows where to look, and the bar at the
// top says what is happening. The demo page and the try page both use this.
import { modelIcon } from '/cues.js'
import { $, makeGlow } from '/common.js'
import { players } from '/player.js'
import { showListening, speech } from '/questions.js'

// Inert blocks real pointer, keyboard and focus interactions, while scripted clicks still work.
const guided = !!$('#demo') || location.hash === '#demo'
if (guided) {
  document.body.classList.add('guided-page')
  for (const panel of document.querySelectorAll('main > :not(.top)')) panel.inert = true
  if ($('#try')) $('#links').hidden = true
}

const model = document.createElement('span')
model.className = 'model-cue'
model.hidden = true
$('#show').prepend(model)
const names = { saaras: 'Saaras v4', 'sarvam-105b': 'Sarvam 105B', clone: 'Voice Cloning', bulbul: 'Bulbul v3', 'sarvam-translate': 'Sarvam Translate' }

let tour = null // what is running now

class Stopped extends Error {}

export const isPlaying = () => tour !== null

/** Runs a demo from beginning to end. False when the person stopped it. */
export async function playTour(perform) {
  stopTour()
  const mine = (tour = { held: false, glow: makeGlow(), playing: null })
  document.body.classList.add('tour-running')
  for (const item of document.querySelectorAll('.top > :not(#show)')) item.inert = true
  $('#show').hidden = false
  $('#links').hidden = true
  $('#show .hold').textContent = 'Pause'
  try {
    await perform(guide(mine))
    return true
  } catch (problem) {
    if (problem instanceof Stopped) return false
    throw problem
  } finally {
    if (tour === mine) stopTour()
  }
}

export function stopTour() {
  if (!tour) return
  model.hidden = true
  tour.glow.remove()
  tour.playing?.pause()
  tour = null
  showListening(false)
  for (const player of players) player.pause()
  speech?.pause()
  document.body.classList.remove('tour-running', 'tour-paused')
  if ($('#demo')) {
    $('#show').hidden = true
    $('#links').hidden = false
    for (const item of document.querySelectorAll('.top > :not(#show)')) item.inert = false
  } else {
    $('#show strong').textContent = 'How It Works'
    $('#show .hold').hidden = true
  }
}

/** What a demo can do. Every step stops here when the person leaves the tour, and waits during Pause. */
function guide(mine) {
  /** Waits until something is true, or until the time is over. False means that the time was over. */
  const until = async (ready, limit = Infinity) => {
    let left = limit
    let before = performance.now()
    do {
      await new Promise((done) => setTimeout(done, 30))
      if (tour !== mine) throw new Stopped()
      const now = performance.now()
      if (!mine.held) left -= now - before
      before = now
    } while (mine.held || (left > 0 && !ready()))
    return left > 0
  }
  const rest = (milliseconds) => until(() => false, milliseconds)
  const point = (element) => {
    mine.glow.to(element)
    element?.scrollIntoView({ block: 'nearest', behavior: 'smooth' }) // for small windows
  }
  const say = (text, target, id) => {
    model.hidden = !id
    if (id) {
      const icon = new Image()
      icon.src = modelIcon(id)
      icon.alt = ''
      model.replaceChildren(icon, names[id])
    }
    $('#show strong').textContent = text
    point($(target))
  }
  const play = (player) => {
    mine.playing = player
    player.play()
  }
  const pause = () => {
    mine.playing?.pause()
    mine.playing = null
  }
  /** Something else that already plays, so that Pause and Resume work on it too. */
  const follow = (player) => (mine.playing = player)

  /** Lets Sarvam AI answer the open question, and shows its popup. */
  const askSarvamAi = async (continueInPanel) => {
    say('Estimate from Sarvam AI', '.ask-ai', 'sarvam-105b')
    await rest(900)
    $('.ask-ai').click()
    point(null)
    await until(() => !$('.sarvam .busy'), 20000)
    await rest(450)
    say('Listen to the estimate', '.sarvam', 'bulbul')
    point(null)
    $('.sarvam .listen')?.click()
    follow(speech)
    await until(() => !speech || speech.error || speech.ended, 24000)
    follow(null)
    await rest(850)
    if (continueInPanel && $('.sarvam')) await continueInPanel($('.sarvam'))
    $('.sarvam')?.close()
  }
  return { until, rest, point, say, play, pause, follow, askSarvamAi }
}

$('#show .hold').onclick = () => {
  if (!tour) return
  tour.held = !tour.held
  document.body.classList.toggle('tour-paused', tour.held)
  $('#show .hold').textContent = tour.held ? 'Resume' : 'Pause'
  if (tour.held) tour.playing?.pause()
  else if (tour.playing && !tour.playing.ended) tour.playing.play()?.catch(() => {})
}
