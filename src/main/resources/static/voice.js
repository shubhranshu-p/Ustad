// Recording from the microphone, and taking the sound out of a video.

/**
 * Starts recording. Returns stop(), and "done", which gives the finished clip.
 * onLevels receives 24 numbers from 0 to 1 many times a second, to draw the voice.
 */
export async function record(onLevels, seconds) {
  let microphone
  try {
    microphone = await navigator.mediaDevices.getUserMedia({ audio: true })
  } catch {
    throw new Error('Ustad could not use the microphone. Allow it in your browser and try again.')
  }
  const recorder = new MediaRecorder(microphone)
  const pieces = []

  const context = new AudioContext()
  const analyser = context.createAnalyser()
  analyser.fftSize = 128
  analyser.smoothingTimeConstant = 0.7
  context.createMediaStreamSource(microphone).connect(analyser)
  const data = new Uint8Array(analyser.frequencyBinCount)
  const draw = setInterval(() => {
    analyser.getByteFrequencyData(data)
    onLevels(Array.from({ length: 24 }, (_, i) => data[i + 1] / 255))
  }, 50)

  const stop = () => recorder.state !== 'inactive' && recorder.stop()
  const limit = setTimeout(stop, seconds * 1000)
  const done = new Promise((resolve) => {
    recorder.ondataavailable = (event) => pieces.push(event.data)
    recorder.onstop = () => {
      clearInterval(draw)
      clearTimeout(limit)
      microphone.getTracks().forEach((track) => track.stop())
      context.close()
      resolve(new Blob(pieces, { type: pieces[0]?.type || recorder.mimeType || 'audio/webm' }))
    }
  })
  recorder.start()
  return { stop, done }
}

const RATE = 16000 // 16,000 numbers a second is enough for speech, and keeps files small

/** Takes the sound out of a video. Gives a WAV file and its length in seconds. */
export async function soundOf(video) {
  const context = new AudioContext()
  let sound
  try {
    sound = await context.decodeAudioData(await video.arrayBuffer())
  } catch {
    throw new Error('Ustad could not find any sound in this video. Try an MP4 file.')
  } finally {
    context.close()
  }
  // One channel, at 16,000 numbers a second.
  const offline = new OfflineAudioContext(1, Math.ceil(sound.duration * RATE), RATE)
  const source = offline.createBufferSource()
  source.buffer = sound
  source.connect(offline.destination)
  source.start()
  const samples = (await offline.startRendering()).getChannelData(0)
  return { file: wav(samples), seconds: sound.duration }
}

/** Writes sound as a WAV file: a header of 44 bytes, and then every number as 2 bytes. */
function wav(samples) {
  const bytes = new DataView(new ArrayBuffer(44 + samples.length * 2))
  const text = (at, word) => [...word].forEach((letter, i) => bytes.setUint8(at + i, letter.charCodeAt(0)))
  text(0, 'RIFF')
  bytes.setUint32(4, 36 + samples.length * 2, true)
  text(8, 'WAVEfmt ')
  bytes.setUint32(16, 16, true)
  bytes.setUint16(20, 1, true)
  bytes.setUint16(22, 1, true)
  bytes.setUint32(24, RATE, true)
  bytes.setUint32(28, RATE * 2, true)
  bytes.setUint16(32, 2, true)
  bytes.setUint16(34, 16, true)
  text(36, 'data')
  bytes.setUint32(40, samples.length * 2, true)
  samples.forEach((each, i) => bytes.setInt16(44 + i * 2, Math.max(-1, Math.min(1, each)) * 32767, true))
  return new Blob([bytes], { type: 'audio/wav' })
}
