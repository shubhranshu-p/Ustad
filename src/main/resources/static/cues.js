// Short local UI effects. A missing answer has a lower, descending sound.
const sounds = new Map()
export function cue(index) {
  const audio = sounds.get(index) || new Audio('/demo/cue-' + index + '.wav')
  sounds.set(index, audio)
  audio.currentTime = 0
  audio.play().catch(() => {})
}
export const modelIcon = id => '/models/' + id + (id === 'clone' ? '.svg' : '.png')
