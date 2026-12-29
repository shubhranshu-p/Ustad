// Small helpers that every page uses.

export const languages = {
  'en-IN': 'English',
  'hi-IN': 'Hindi · हिन्दी',
  'bn-IN': 'Bengali · বাংলা',
  'gu-IN': 'Gujarati · ગુજરાતી',
  'kn-IN': 'Kannada · ಕನ್ನಡ',
  'ml-IN': 'Malayalam · മലയാളം',
  'mr-IN': 'Marathi · मराठी',
  'od-IN': 'Odia · ଓଡ଼ିଆ',
  'pa-IN': 'Punjabi · ਪੰਜਾਬੀ',
  'ta-IN': 'Tamil · தமிழ்',
  'te-IN': 'Telugu · తెలుగు',
}

/** The English name only, such as Odia. */
export const nameOf = (code) => languages[code].split(' ')[0]

export const $ = (selector, from = document) => from.querySelector(selector)

export const load = async (file) => (await fetch(file)).json()

export const wait = (milliseconds) => new Promise((done) => setTimeout(done, milliseconds))

export const clock = (seconds) => `0:${String(Math.floor(seconds)).padStart(2, '0')}`

export function add(parent, tag, className = '', text = '') {
  const element = document.createElement(tag)
  if (className) element.className = className
  element.textContent = text
  parent.append(element)
  return element
}

export function addButton(parent, className, text, action) {
  const button = add(parent, 'button', className, text)
  button.type = 'button'
  button.onclick = action
  return button
}

/** Fills a menu with languages. */
export function choose(select, codes, changed) {
  for (const code of codes) select.add(new Option(languages[code], code))
  select.onchange = () => changed(select.value)
}

/** A glowing frame that stays around one control and shows where to look. */
export function makeGlow() {
  const frame = add(document.body, 'div', 'glow')
  let target
  const follow = () => {
    if (!frame.isConnected) return
    const place = target?.getBoundingClientRect()
    frame.hidden = !place?.width
    if (place?.width) {
      const edge = 8
      frame.style.transform = `translate(${place.left - edge}px, ${place.top - edge}px)`
      frame.style.width = `${place.width + edge * 2}px`
      frame.style.height = `${place.height + edge * 2}px`
    }
    requestAnimationFrame(follow)
  }
  follow()
  return { to: (element) => (target = element), remove: () => frame.remove() }
}

/** Moves a copy of a question from one place on the page to another. */
export async function fly(question, from, to) {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return
  const start = from.getBoundingClientRect()
  const end = to.getBoundingClientRect()
  const note = add(document.body, 'div', 'flying', question)
  note.style.left = `${start.left}px`
  note.style.top = `${start.top}px`
  const move = `translate(${end.left + 20 - start.left}px, ${end.top + 60 - start.top}px)`
  await note.animate([{ transform: 'none' }, { transform: move, offset: 0.85 }, { transform: move, opacity: 0 }], {
    duration: 1100,
    easing: 'cubic-bezier(.4, 0, .2, 1)',
  }).finished
  note.remove()
}
