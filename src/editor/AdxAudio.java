package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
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

	/**
	 * Loads a .adx file (validated as CRI ADX) or converts a .wav file into PES 2013 CRI ADX
	 * (24,000 Hz mono, 4-bit ADPCM, 18-byte blocks, 500 Hz cutoff).
	 */
	public static byte[] loadOrEncode(File f) throws IOException {
		byte[] raw = Files.readAllBytes(f.toPath());
		if (raw.length >= 24 && (raw[0] & 0xFF) == 0x80 && (raw[1] & 0xFF) == 0x00) {
			decode(raw); // validate
			return raw;
		}
		return encodeWav(f);
	}

	/** Converts any WAV readable by Java Sound into 24,000 Hz mono CRI ADX. */
	public static byte[] encodeWav(File wavFile) throws IOException {
		AudioInputStream src;
		try {
			src = AudioSystem.getAudioInputStream(wavFile);
		} catch (Exception e) {
			throw new IOException("Unsupported audio file (use .wav or .adx): " + e.getMessage(), e);
		}
		try {
			AudioFormat base = src.getFormat();
			AudioFormat pcmFmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, base.getSampleRate(),
					16, base.getChannels(), base.getChannels() * 2, base.getSampleRate(), false);
			AudioInputStream pcmIn = AudioSystem.getAudioInputStream(pcmFmt, src);
			ByteArrayOutputStream bo = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int n;
			while ((n = pcmIn.read(buf)) > 0) bo.write(buf, 0, n);
			pcmIn.close();
			byte[] raw = bo.toByteArray();
			int ch = pcmFmt.getChannels();
			int frames = raw.length / (2 * ch);
			if (frames <= 0) throw new IOException("Empty audio file.");
			short[] mono = new short[frames];
			for (int i = 0; i < frames; i++) {
				int sum = 0;
				for (int c = 0; c < ch; c++) {
					int o = (i * ch + c) * 2;
					sum += (short) ((raw[o] & 0xFF) | (raw[o + 1] << 8));
				}
				mono[i] = (short) (sum / ch);
			}
			int targetRate = 24000;
			short[] resampled = resample(mono, (int) Math.round(pcmFmt.getSampleRate()), targetRate);
			return encodePcm(resampled, targetRate);
		} finally {
			src.close();
		}
	}

	private static short[] resample(short[] in, int inRate, int outRate) {
		if (inRate == outRate || in.length < 2) return in;
		int outLen = Math.max(1, (int) Math.round((long) in.length * (double) outRate / inRate));
		short[] out = new short[outLen];
		double step = (double) (in.length - 1) / Math.max(1, outLen - 1);
		for (int i = 0; i < outLen; i++) {
			double pos = i * step;
			int idx = (int) pos;
			double frac = pos - idx;
			int s0 = in[idx];
			int s1 = idx + 1 < in.length ? in[idx + 1] : s0;
			out[i] = (short) Math.round(s0 + (s1 - s0) * frac);
		}
		return out;
	}

	/** Encodes 16-bit mono PCM samples into standard CRI ADX (4-bit ADPCM, 18-byte blocks). */
	public static byte[] encodePcm(short[] samples, int sampleRate) {
		final int cutoff = 500;
		final int blockSize = 18;
		final int samplesPerBlock = 32;
		final int dataOff = 32; // copyrightOff = 28 -> "(c)CRI" at bytes 26..31

		double a = Math.sqrt(2.0) - Math.cos(2.0 * Math.PI * cutoff / sampleRate);
		double b = Math.sqrt(2.0) - 1.0;
		double c = (a - Math.sqrt((a + b) * (a - b))) / b;
		int coef1 = (int) Math.floor(c * 8192.0);
		int coef2 = (int) Math.floor(-(c * c) * 4096.0);

		int totalSamples = samples.length;
		int blocks = (totalSamples + samplesPerBlock - 1) / samplesPerBlock;
		byte[] out = new byte[dataOff + blocks * blockSize + blockSize]; // +18 B end marker

		// CRI ADX v3 header (big-endian)
		out[0] = (byte) 0x80;
		out[1] = 0x00;
		putBe16(out, 2, dataOff - 4);
		out[4] = 3; // standard ADX
		out[5] = (byte) blockSize;
		out[6] = 4; // 4-bit
		out[7] = 1; // mono
		putBe32(out, 8, sampleRate);
		putBe32(out, 12, totalSamples);
		putBe16(out, 16, cutoff);
		out[18] = 3; // version 3
		out[19] = 0; // flags
		byte[] cri = "(c)CRI".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		System.arraycopy(cri, 0, out, dataOff - 6, 6);

		int s1 = 0, s2 = 0;
		int[] pred = new int[samplesPerBlock];
		for (int blk = 0; blk < blocks; blk++) {
			int base = blk * samplesPerBlock;
			int maxErr = 0;
			int t1 = s1, t2 = s2;
			for (int i = 0; i < samplesPerBlock; i++) {
				int target = base + i < totalSamples ? samples[base + i] : 0;
				int p = (coef1 * t1 + coef2 * t2) >> 12;
				int err = Math.abs(target - p);
				if (err > maxErr) maxErr = err;
				t2 = t1;
				t1 = target;
			}
			int scale = Math.max(1, Math.min(0x7FFF, (maxErr + 6) / 7));
			int frameOff = dataOff + blk * blockSize;
			putBe16(out, frameOff, scale - 1);

			for (int i = 0; i < samplesPerBlock; i++) {
				int target = base + i < totalSamples ? samples[base + i] : 0;
				int p = (coef1 * s1 + coef2 * s2) >> 12;
				int diff = target - p;
				int nib = (int) Math.round((double) diff / scale);
				if (nib > 7) nib = 7;
				else if (nib < -8) nib = -8;
				int samp = nib * scale + p;
				if (samp > 32767) samp = 32767;
				else if (samp < -32768) samp = -32768;
				s2 = s1;
				s1 = samp;
				pred[i] = nib & 0x0F;
			}
			for (int i = 0; i < 16; i++) {
				out[frameOff + 2 + i] = (byte) ((pred[i * 2] << 4) | pred[i * 2 + 1]);
			}
		}

		// End-of-stream marker
		int endOff = dataOff + blocks * blockSize;
		out[endOff] = (byte) 0x80;
		out[endOff + 1] = 0x01;
		putBe16(out, endOff + 2, 14);
		return out;
	}

	private static void putBe16(byte[] b, int o, int v) {
		b[o] = (byte) ((v >>> 8) & 0xFF);
		b[o + 1] = (byte) (v & 0xFF);
	}

	private static void putBe32(byte[] b, int o, int v) {
		b[o] = (byte) ((v >>> 24) & 0xFF);
		b[o + 1] = (byte) ((v >>> 16) & 0xFF);
		b[o + 2] = (byte) ((v >>> 8) & 0xFF);
		b[o + 3] = (byte) (v & 0xFF);
	}
}
