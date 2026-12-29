import { cue, modelIcon } from '/cues.js'
import { $, add, addButton, wait } from '/common.js'

// The pictures are Sarvam's own, from the model page.
const models = [
  ['saaras', 'Saaras v4', 'saaras:v4', 'Speech to text. It also finds the language by itself.'],
  ['sarvam-105b', 'Sarvam 105B', 'sarvam-105b', 'Translates the lesson, writes the sample questions and answers yours.'],
  ['sarvam-translate', 'Sarvam Translate v1', 'sarvam-translate:v1', 'Carries questions and answers between the learner and the tutor.'],
  ['clone', 'Instant Voice Cloning', 'Voice cloning', 'Dubs lessons in the speaker’s voice with permission.'],
  ['bulbul', 'Bulbul v3', 'bulbul:v3', 'Text to speech. It speaks the lesson and the answers.'],
]

const calm = matchMedia('(prefers-reduced-motion: reduce)').matches

export function inviteToWalkthrough() {
  const dialog = add(document.body, 'dialog', 'invite walkthrough')
  dialog.setAttribute('aria-labelledby', 'walkthrough-title')
  add(dialog, 'h2', '', 'How does a video become a lesson?').id = 'walkthrough-title'
  add(dialog, 'p', '', 'Watch a tutor share a bicycle repair lesson. Hear the lesson in Hindi.')
  const row = add(dialog, 'nav')
  addButton(row, 'big', 'How It Works', () => slideTo('/try.html#demo', dialog))
  addButton(row, 'quiet', 'Watch again', () => { dialog.close(); $('#play-demo').click() })
  dialog.onclose = () => dialog.remove()
  dialog.showModal()
}

export function inviteToTry() {
  const dialog = add(document.body, 'dialog', 'invite')
  add(dialog, 'h2', '', 'Five Sarvam technologies power Ustad.')
  const list = add(dialog, 'ul', 'models')
  models.forEach(([picture, name, id, purpose], i) => {
    const row = add(list, 'li')
    if (!calm) row.addEventListener('animationstart', () => {
      if (dialog.open && !document.hidden) cue(i + 1)
    }, { once: true })
    row.style.animationDelay = `${300 + i * 450}ms`
    Object.assign(add(row, 'img'), { src: modelIcon(picture), alt: '' })
    add(add(row, 'strong', '', name), 'code', '', id)
    add(row, 'span', '', purpose)
  })
  add(dialog, 'h3', '', 'Now try it yourself.')
  add(dialog, 'p', '', 'Sign in as a judge to upload a video or try our sample.')
  const row = add(dialog, 'nav')
  addButton(row, 'big', 'Try it yourself', () => location.assign('/try.html'))
  addButton(row, 'quiet', 'Back to the demo', () => location.assign('/#demo'))
  dialog.onclose = () => dialog.remove()
  dialog.showModal()
}

/** Slides this page away to the left. The next page slides in from the right. */
export async function slideTo(address, dialog = null) {
  dialog?.close()
  for (const video of document.querySelectorAll('video')) video.pause()
  if (!calm) {
    document.body.style.overflow = 'hidden'
    const slide = $('main').animate([{ transform: 'none' }, { transform: 'translateX(-100vw)' }], { duration: 420, easing: 'cubic-bezier(.6, 0, .8, .4)', fill: 'forwards' })
    await Promise.race([slide.finished, wait(600)]) // a window in the background does not draw, so it would wait forever
  }
  const samePage = new URL(address, location).pathname === location.pathname
  location.href = address
  if (samePage) location.reload() // otherwise only the part after # would change
}
