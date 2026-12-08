package editor;

import java.io.IOException;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;

/**
 * Pure Java 8 decoder and player for CRI ADX 4-bit ADPCM audio clips used in PES 2013
 * commentary archives ({@code dt00_<lang>.img}, knowledge doc 22 & doc 29).
 */
public final class AdxAudio {
	public static final class Pcm {
		public final int sampleRate;
		public final int channels;
		public final int sampleCount;
		public final byte[] pcm16le;

		Pcm(int sampleRate, int channels, int sampleCount, byte[] pcm16le) {
			this.sampleRate = sampleRate;
			this.channels = channels;
			this.sampleCount = sampleCount;
			this.pcm16le = pcm16le;
		}

		public double durationSeconds() {
			return sampleRate > 0 ? (double) sampleCount / sampleRate : 0.0;
		}
	}

	private static Clip activeClip;

	private AdxAudio() {
	}

	private static int be16(byte[] b, int o) {
		return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
	}

	private static int be32(byte[] b, int o) {
		return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
	}

	/** Decodes a CRI ADX byte buffer into 16-bit signed little-endian PCM. */
	public static Pcm decode(byte[] adx) throws IOException {
		if (adx == null || adx.length < 24 || (adx[0] & 0xFF) != 0x80 || (adx[1] & 0xFF) != 0x00) {
			throw new IOException("Not a CRI ADX audio clip.");
		}
		int dataOff = be16(adx, 2) + 4;
		int encType = adx[4] & 0xFF;
		int blockSize = adx[5] & 0xFF;
		int bitDepth = adx[6] & 0xFF;
		int channels = adx[7] & 0xFF;
		int sampleRate = be32(adx, 8);
		int totalSamples = be32(adx, 12);
		int cutoff = be16(adx, 16);

		if (encType != 3 || bitDepth != 4 || blockSize < 4 || channels < 1 || channels > 2 || sampleRate <= 0) {
			throw new IOException("Unsupported ADX format (type=" + encType + ", ch=" + channels + ", bits=" + bitDepth + ").");
		}
		if (dataOff >= adx.length || totalSamples <= 0) {
			throw new IOException("Empty or truncated ADX clip.");
		}

		// Standard CRI ADX IIR filter coefficients
		double a = Math.sqrt(2.0) - Math.cos(2.0 * Math.PI * cutoff / sampleRate);
		double b = Math.sqrt(2.0) - 1.0;
		double c = (a - Math.sqrt((a + b) * (a - b))) / b;
		int coef1 = (int) Math.floor(c * 8192.0);
		int coef2 = (int) Math.floor(-(c * c) * 4096.0);

		int samplesPerBlock = (blockSize - 2) * 2;
		int[] s1 = new int[channels];
		int[] s2 = new int[channels];
		byte[] pcm = new byte[totalSamples * channels * 2];

		int pos = dataOff;
		int sampleIdx = 0;
		while (sampleIdx < totalSamples && pos + blockSize * channels <= adx.length) {
			int todo = Math.min(samplesPerBlock, totalSamples - sampleIdx);
			for (int ch = 0; ch < channels; ch++) {
				int frameOff = pos + ch * blockSize;
				int scale = be16(adx, frameOff) + 1;
				int p1 = s1[ch], p2 = s2[ch];
				for (int i = 0; i < todo; i++) {
					int byt = adx[frameOff + 2 + (i >> 1)] & 0xFF;
					int nib = (i & 1) == 0 ? (byt >> 4) : (byt & 0x0F);
					if (nib >= 8) nib -= 16;
					int delta = nib * scale;
					int samp = delta + ((coef1 * p1 + coef2 * p2) >> 12);
					if (samp > 32767) samp = 32767;
					else if (samp < -32768) samp = -32768;
					p2 = p1;
					p1 = samp;
					int outPos = ((sampleIdx + i) * channels + ch) * 2;
					pcm[outPos] = (byte) (samp & 0xFF);
					pcm[outPos + 1] = (byte) ((samp >> 8) & 0xFF);
				}
				s1[ch] = p1;
				s2[ch] = p2;
			}
			pos += blockSize * channels;
			sampleIdx += todo;
		}
		return new Pcm(sampleRate, channels, sampleIdx, pcm);
	}

	/** Stops any currently playing clip and plays the decoded ADX clip asynchronously. */
	public static synchronized void play(byte[] adx) throws IOException {
		stop();
		Pcm pcm = decode(adx);
		try {
			AudioFormat fmt = new AudioFormat(pcm.sampleRate, 16, pcm.channels, true, false);
			final Clip clip = AudioSystem.getClip();
			clip.open(fmt, pcm.pcm16le, 0, pcm.pcm16le.length);
			clip.addLineListener(new LineListener() {
				public void update(LineEvent event) {
					if (event.getType() == LineEvent.Type.STOP) {
						clip.close();
					}
				}
			});
			activeClip = clip;
			clip.start();
		} catch (Exception e) {
			throw new IOException("Could not play audio: " + e.getMessage(), e);
		}
	}

	public static synchronized void stop() {
		if (activeClip != null) {
			try {
				activeClip.stop();
				activeClip.close();
			} catch (Exception ignored) {
				// ignore
			}
			activeClip = null;
		}
	}
}
