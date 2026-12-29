// The popup for "Ask Sarvam AI". It shows what Sarvam gets, the transcript of the original video
// and the question, and then what Sarvam answers.
import { $, add, addButton, languages, wait } from '/common.js'

/**
 * transcript  {lines, language} of the original video
 * reply       the promise of {answer}
 * It is done when the answer is on the screen.
 * say         the words of the page in the language of the question, "code"
 */
export async function showAiPopup({ transcript, question, reply, say, code, listenButton }) {
  $('.sarvam')?.close()
  const popup = add(document.body, 'dialog', 'sarvam')
  popup.inert = document.body.classList.contains('guided-page')
  popup.lang = code
  const header = add(popup, 'header')
  const logo = add(header, 'img')
  logo.src = '/models/sarvam.svg'
  logo.alt = 'Sarvam AI'
  if (popup.inert) add(header, 'small', '', 'Saved example')
  if (!popup.inert) addButton(header, 'close quiet', say.close, () => popup.close())

  const details = add(popup, 'details')
  const label = add(details, 'summary', '', `${say.said} `)
  add(label, 'small', '', languages[transcript.language])
  const list = add(details, 'ol')
  list.lang = transcript.language
  transcript.lines.forEach((line, i) => (add(list, 'li', 'pasted', line).style.animationDelay = `${i * 110}ms`))

  add(popup, 'h3', '', say.yours)
  const asked = add(popup, 'p', 'asked pasted', question)
  asked.style.animationDelay = `${transcript.lines.length * 110 + 150}ms`
  const answer = add(popup, 'p', 'answer busy')
  answer.ariaLive = 'polite'

  // It is not modal, so that the demo that plays by itself can still be stopped.
  const leave = (event) => {
    if (popup.inert) return
    if (event.key === 'Escape' || (event.type === 'pointerdown' && !popup.contains(event.target) && !event.target.closest('#show'))) popup.close()
  }
  document.addEventListener('pointerdown', leave)
  document.addEventListener('keydown', leave)
  popup.onclose = () => {
    document.removeEventListener('pointerdown', leave)
    document.removeEventListener('keydown', leave)
    popup.remove()
  }
  popup.show()

  const shown = wait(transcript.lines.length * 110 + 900) // first everything is in, then the answer
  try {
    const result = await reply
    await shown
    answer.textContent = result.answer
    listenButton(popup, result)
    add(popup, 'span', 'from', say.byAi)
  } catch (problem) {
    answer.textContent = problem.message
    answer.classList.add('failed')
  }
  answer.classList.remove('busy')
}
