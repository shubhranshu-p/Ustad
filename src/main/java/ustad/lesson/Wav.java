package ustad.lesson;

import org.springframework.http.HttpStatus;

import ustad.UstadException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A simple sound: one channel, and "rate" samples for each second. Each sample is a number that
 * says where the loudspeaker stands at that moment.
 */
public record Wav(int rate, short[] samples) {

    private static final int QUIET = 260; // about 42 dB below the loudest possible sound

    /** Reads an uncompressed 16-bit WAV file. Two channels become one. */
    public static Wav read(byte[] file) {
        ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        if (file.length < 44 || !name(file, 0).equals("RIFF") || !name(file, 8).equals("WAVE")) {
            throw unreadable();
        }
        int channels = 0;
        int rate = 0;
        // The file is a row of chunks. Each has a name of 4 letters, its size, and its data.
        for (int at = 12; at + 8 <= file.length; ) {
            String chunk = name(file, at);
            int start = at + 8;
            // A file that is still being written when it is sent can have a size that is too big.
            int size = (int) Math.min(data.getInt(at + 4) & 0xffffffffL, file.length - start);
            if (chunk.equals("fmt ") && size >= 16) {
                channels = data.getShort(start + 2);
                rate = data.getInt(start + 4);
                if (data.getShort(start + 14) != 16) {
                    throw unreadable();
                }
            } else if (chunk.equals("data")) {
                if (channels < 1 || channels > 2 || rate < 8000 || rate > 48000) {
                    throw unreadable();
                }
                short[] samples = new short[size / 2 / channels];
                for (int i = 0; i < samples.length; i++) {
                    int sum = 0;
                    for (int c = 0; c < channels; c++) {
                        sum += data.getShort(start + (i * channels + c) * 2);
                    }
                    samples[i] = (short) (sum / channels);
                }
                return new Wav(rate, samples);
            }
            at = start + size + size % 2;
        }
        throw unreadable();
    }

    public byte[] toFile() {
        ByteBuffer file =
                ByteBuffer.allocate(44 + samples.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        file.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + samples.length * 2);
        file.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        file.putShort((short) 1).putShort((short) 1); // uncompressed, one channel
        file.putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        file.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(samples.length * 2);
        for (short sample : samples) {
            file.putShort(sample);
        }
        return file.array();
    }

    public double seconds() {
        return (double) samples.length / rate;
    }

    Wav slice(int from, int to) {
        return new Wav(rate, Arrays.copyOfRange(samples, from, to));
    }

    /** Prefer a quiet 100 ms window near the cut. Keep at least six seconds for the tail. */
    int nextCut(int start) {
        int max = rate * 299 / 10;
        if (samples.length - start <= max) return samples.length;
        int limit = Math.min(start + max, samples.length - 6 * rate);
        int width = rate / 10;
        int cut = limit;
        long lowest = Long.MAX_VALUE;
        for (int end = limit; end >= limit - 3 * rate; end -= width) {
            long energy = 0;
            for (int i = end - width; i < end; i++) energy += Math.abs((int) samples[i]);
            if (energy < lowest) {
                lowest = energy;
                cut = end - width / 2;
                if (energy == 0) break;
            }
        }
        return cut;
    }

    public boolean isSilent() {
        for (short sample : samples) {
            if (Math.abs(sample) > QUIET) {
                return false;
            }
        }
        return true;
    }

    /** Cuts the silence before and after the words. */
    public Wav trimmed() {
        int from = 0;
        int to = samples.length;
        while (from < to && Math.abs(samples[from]) <= QUIET) {
            from++;
        }
        while (to > from && Math.abs(samples[to - 1]) <= QUIET) {
            to--;
        }
        int edge = rate / 50; // keep a little, so soft first and last letters are not lost
        return new Wav(
                rate,
                Arrays.copyOfRange(
                        samples, Math.max(0, from - edge), Math.min(samples.length, to + edge)));
    }

    /** Adds another sound on top of this one, starting at a moment in seconds. */
    void add(Wav other, double at) {
        int start = (int) (at * rate);
        for (int i = 0; i < other.samples.length && start + i < samples.length; i++) {
            int sum = samples[start + i] + other.samples[i];
            samples[start + i] =
                    (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum));
        }
    }

    private static String name(byte[] file, int at) {
        return new String(file, at, 4, StandardCharsets.US_ASCII);
    }

    private static UstadException unreadable() {
        return new UstadException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The sound of this video could not be read.");
    }
}
