// The two video players and their transcripts. The demo page and the try page both use this.
import { $, add, addButton, clock } from '/common.js'

const shapes = { play: 'M6 3l15 9-15 9z', pause: 'M5 3h5v18H5zM14 3h5v18h-5z' }
export const players = []
let active = null // the player that played last

/**
 * A video with its own play bar and transcript. It can play its own sound, or show the pictures
 * without sound and play another voice next to them.
 */
export class Player {
  constructor(box, panel) {
    this.box = box
    this.panel = panel
    this.pictures = $('video', box)
    this.voice = new Audio()
    this.voice.preload = 'auto'
    this.sound = this.pictures // the one you hear, which also keeps the time
    this.length = 1
    this.lines = []
    this.items = []
    this.button = addButton($('.bar', box), '', '', () => this.toggle())
    this.button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path/></svg>'
    this.pictures.onclick = () => this.toggle()
    this.slider = add($('.bar', box), 'input')
    Object.assign(this.slider, { type: 'range', min: 0, max: 1, step: 0.01, value: 0 })
    this.slider.ariaLabel = 'Position in the video'
    this.slider.oninput = () => this.go(Number(this.slider.value))
    this.time = add($('.bar', box), 'output')
    $('.toggle', box).onclick = () => this.showTranscript(this.panel.hidden)
    players.push(this)
  }

  /** Loads a video. "length" is in seconds. Until it plays, it shows the picture at "preview" seconds. */
  open(file, length, preview = 0) {
    this.pictures.src = file
    this.fresh = preview > 0
    if (this.fresh) this.pictures.currentTime = preview
    this.length = length
    this.slider.max = length
  }

  toggle() {
    if (this.sound.paused) this.play()
    else this.pause()
  }

  play() {
    active = this
    for (const other of players) if (other !== this) other.pause()
    if (this.fresh || this.sound.ended || this.sound.currentTime >= this.length - 0.1) this.go(0)
    this.sound.play().catch(() => {})
    this.pictures.play().catch(() => {})
  }

  pause() {
    this.sound.pause()
    this.pictures.pause()
  }

  go(seconds) {
    this.fresh = false
    this.sound.currentTime = seconds
    this.pictures.currentTime = seconds
  }

  /** Changes the voice and carries on from the same moment. Without a file, the video uses its own sound. */
  speak(file) {
    const { currentTime, paused } = this.sound
    this.pause()
    this.sound = file ? this.voice : this.pictures
    this.pictures.muted = Boolean(file)
    if (file) this.voice.src = file
    this.sound.currentTime = currentTime
    if (!paused) this.play()
  }

  /** An open transcript takes the place of the questions, next to the videos. */
  showTranscript(open) {
    this.panel.hidden = !open
    const any = players.some((player) => !player.panel.hidden)
    $('#read').hidden = !any
    $('.ask').hidden = any
    $('.toggle', this.box).ariaExpanded = open
    $('.toggle', this.box).textContent = open ? 'Hide transcript' : 'Show transcript'
  }

  /** Fills the transcript. A line is {start, text}. Click a sentence to hear it. */
  read(lines, language) {
    const list = $('ol', this.panel)
    list.lang = language
    list.replaceChildren()
    this.lines = lines
    this.items = lines.map((line) => {
      const item = add(list, 'li')
      const button = addButton(item, '', '', () => {
        this.go(line.start)
        this.play()
      })
      add(button, 'span', '', clock(line.start))
      add(button, 'span', '', line.text)
      return item
    })
    this.current = undefined
  }

  /** Runs before every screen refresh. */
  refresh() {
    const now = this.fresh ? 0 : this.sound.currentTime
    const playing = !this.sound.paused && !this.sound.ended
    const pictures = this.pictures
    if (this.sound === this.voice && playing && !pictures.seeking && !pictures.ended && Math.abs(pictures.currentTime - now) > 0.12) {
      pictures.currentTime = now
    }
    if (this.sound === this.voice && this.sound.ended) pictures.pause()
    this.slider.value = now
    this.slider.style.setProperty('--done', `${Math.min(100, (now / this.length) * 100)}%`)
    this.time.textContent = `${clock(now)} / ${clock(this.length)}`
    if (this.playing !== playing) {
      this.playing = playing
      this.box.classList.toggle('playing', playing)
      this.button.ariaLabel = playing ? 'Pause' : 'Play'
      $('path', this.button).setAttribute('d', playing ? shapes.pause : shapes.play)
    }
    // Both transcripts show the sentence of the video that played last.
    const at = active ? active.sound.currentTime : now
    const current = at > 0 ? this.lines.findLastIndex((line) => at >= line.start - 0.05) : -1
    if (this.current !== current && this.items.length) {
      this.current = current
      this.items.forEach((item, i) => item.classList.toggle('now', i === current))
      const top = this.items[Math.max(0, current)].offsetTop
      this.panel.scrollTo({ top: top - this.panel.clientHeight / 3, behavior: 'smooth' })
    }
  }
}

/** Call this once, after both players exist. */
export function startPlayers() {
  const refresh = () => {
    for (const player of players) player.refresh()
    requestAnimationFrame(refresh)
  }
  refresh()
  $('#back').onclick = () => players.forEach((player) => player.showTranscript(false))
}

export function forgetActive() {
  active = null
}
