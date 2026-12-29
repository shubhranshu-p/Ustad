// Saved walkthrough with no server requests. A tutor uploads our sample video and gets a key.
// A learner pastes the key, hears three lines and asks three questions.
// The next question is not in the video, so Sarvam AI makes an estimate. The narration is pre-generated.
import { $, add, nameOf } from '/common.js'
import { showListening, listenButton, speech } from '/questions.js'
import { inviteToTry } from '/invite.js'
import { playTour } from '/tour.js'
import { original, followUp, bicycle, previewUpload, price, dubbed, bikeSteps, showBikeStep, switchRole } from '/try.js'

const LANGUAGE = bikeSteps[0].code
const NOT_IN_THE_VIDEO = 'नई ट्यूब की कीमत कितनी है?' // How much is a new inner tube?

async function perform({ until, rest, point, say, play, follow, askSarvamAi }) {
  const priceAudio = new Audio('/demo/askprice-hi.m4a')
  const sizeAudio = new Audio('/demo/asksize-hi.m4a')
  priceAudio.preload = sizeAudio.preload = 'auto'
  const failed = () => $('.panel:not([hidden]) .failed') // for example when there are no credits left

  async function signIn(role) {
    const login = $('#mock-login')
    const roles = $('#choose-role')
    $('#try').classList.add('signing')
    $('#scene').hidden = login.hidden = false
    roles.hidden = true
    const fields = login.querySelectorAll('span')
    for (const field of fields) field.textContent = ''
    say(role === 'tutor' ? 'The tutor signs in' : 'The learner signs in', '#mock-login')
    await rest(700)
    for (const field of fields) {
      for (const digit of crypto.getRandomValues(new Uint8Array(8))) {
        field.textContent += String(digit % 10)
        await rest(75)
      }
    }
    point($('#mock-login button'))
    await rest(750)
    login.hidden = true
    roles.hidden = false
    say('Choose ' + (role === 'tutor' ? 'Tutor' : 'Learner'), role === 'tutor' ? '#choose-role button' : '#choose-role button:last-child')
    await rest(1500)
    switchRole(role)
    $('#scene').hidden = true
    $('#try').classList.remove('signing')
  }

  await signIn('tutor')
  async function typeLesson(selector, caption, text) {
    say(caption, selector)
    await rest(750)
    for (const letter of text) {
      $(selector).value += letter
      await rest(65)
    }
    await rest(1200)
  }
  await typeLesson('#lesson-title', 'Give the lesson a title', bicycle)
  await typeLesson('#lesson-about', 'Describe the skill', 'This tutorial shows you how to fix a puncture in a bicycle tyre.')
  say('Select the sample video', '#sample')
  await rest(2500)
  $('#sample').click()
  say('Choose the language spoken in the video', '#speaks')
  await rest(1800)
  $('#speaks').value = 'en-IN'
  say('The tutor selects English', '#speaks')
  await rest(2400)
  $('#clone').click()
  say('Use the instructor’s voice', '#clone')
  await rest(2000)
  $('#consent').click()
  say('Confirm permission', '#permission')
  await rest(2100)
  say('Upload the video', '#source .big')
  await rest(2200)
  const preparing = previewUpload(rest)
  say('Transcribe the lesson', '#progress', 'saaras')
  await preparing

  say('Preview the original lesson', '#original video')
  original.go(0)
  play(original)
  await until(() => original.sound.currentTime >= 10 || original.sound.ended, 30000)
  original.pause()
  follow(null)
  $('#share').classList.add('ready')
  say('Generate a lesson key', '#generate')
  await rest(1800)
  $('#generate').click()
  say('Copy the lesson key', '#key')
  await rest(2200)
  const key = $('#key').firstChild.textContent
  $('#key').click()
  await rest(1200)
  $('#mock-out').hidden = false
  say('The tutor signs out', '#mock-out')
  await rest(1300)
  $('#mock-out').hidden = true
  await signIn('learner')
  say('The learner pastes the key', '#typed')
  await rest(1800)
  $('#typed').classList.add('masked-key')
  $('#typed').value = key
  await rest(2000)
  say('The learner opens the lesson', '#enter button')
  await rest(1500)
  $('#enter button').click()
  if (!await until(() => !$('#languages').hidden, 10000)) return

  const choice = [...document.querySelectorAll('#languages button')].find((each) => each.textContent.startsWith(nameOf(LANGUAGE)))
  say('Translate into Hindi', '#languages', 'sarvam-105b')
  await rest(1800)
  point(choice)
  await rest(1400)
  choice.click()
  point($('#dubbed .screen'))
  await until(() => !$('#dubbed').classList.contains('empty') || failed(), 40000)
  if ($('#dubbed').classList.contains('empty')) return
  if (!await until(() => dubbed.sound.readyState >= 2 && dubbed.pictures.readyState >= 2, 10000)) return
  play(dubbed)
  for (const [i, step] of bikeSteps.entries()) {
    showBikeStep(step)
    say(['Fix a flat tyre', 'Tools you need', 'Open the tyre'][i] + ' · ' + nameOf(step.code), '#dubbed .screen', i === 0 ? 'clone' : null)
    const next = bikeSteps[i + 1]?.start ?? 13.22
    if (!await until(() => dubbed.sound.currentTime >= next || dubbed.sound.ended, 18000)) break
  }
  dubbed.pause()
  follow(null)
  await rest(700)
  $('#bike-subtitle').hidden = true

  const answered = () => !$('#ask [type=submit]').disabled
  await until(() => $('#ideas button'), 12000)
  if ($('#ideas button')) {
    say('Ask a question about the video', '#ideas button')
    await rest(2400)
    $('#ideas button').click()
    point($('#answer'))
    await until(answered, 20000)
    await rest(450)
    $('#answer .listen')?.click()
    follow(speech)
    await until(() => !speech || speech.ended || speech.error, 15000)
    follow(null)
    await rest(750)
  }

  async function speakQuestion(clip, text, display) {
    follow(clip)
    clip.play().catch(() => {})
    await until(() => {
      const fraction = clip.duration ? Math.min(1, clip.currentTime / clip.duration) : 0
      const words = text.split(' ')
      display(words.slice(0, Math.ceil(words.length * fraction)).join(' '))
      return clip.ended || clip.error
    })
    display(text)
    follow(null)
    await rest(1200)
  }

  say('Ask by voice', '#mic', 'saaras')
  await rest(800)
  showListening(true)
  await speakQuestion(priceAudio, NOT_IN_THE_VIDEO, text => { $('#question').value = text })
  showListening(false)
  $('#question').value = NOT_IN_THE_VIDEO
  $('#ask').requestSubmit()
  await until(answered, 3000)
  await rest(1100)
  await askSarvamAi(async panel => {
    const more = add(panel, 'button', 'big more', '+ अगला सवाल पूछें')
    more.type = 'button'
    say('Ask a follow-up in Sarvam AI', '.sarvam .more')
    await rest(2000)
    more.remove()
    panel.querySelector('.listen')?.remove()
    const prompt = add(panel, 'p', 'asked follow-prompt', '')
    say('Give Sarvam AI the tyre size', '.sarvam .follow-prompt')
    await speakQuestion(sizeAudio, followUp, text => { prompt.textContent = text })
    point(null)
    const answer = add(panel, 'p', 'answer', price.answer)
    listenButton(panel, price)
    panel.append(panel.querySelector('.from'))
    answer.scrollIntoView({block:'nearest'})
    say('Sarvam AI estimates the price', '.sarvam')
    point(null)
    await rest(450)
    panel.querySelector('.listen').click()
    follow(speech)
    await until(() => !speech || speech.error || speech.ended, 24000)
    follow(null)
    await rest(1800)
  })

}

if (location.hash === '#demo') {
  // Refreshing or returning to this page should never start another upload.
  history.replaceState(null, '', '/try.html')
  const title = $('#title')
  title.textContent = 'How It Works'
  title.classList.add('guided')
  document.title = 'Ustad · How It Works'
  const finished = await playTour(perform)
  if (finished) inviteToTry()
}
