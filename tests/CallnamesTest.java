import editor.AdxAudio;
import editor.Callnames;
import editor.EditFile;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Verifies dt0f.img callname catalog loading, Pass/Shot slots, CRI ADX encode/decode, and table rebuild. */
public class CallnamesTest {
	private static void check(boolean cond, String msg) {
		if (!cond) throw new AssertionError("FAIL: " + msg);
		System.out.println("OK   " + msg);
	}

	public static void main(String[] args) throws Exception {
		// 1) Pure Java CRI ADX encode -> decode round-trip on 440 Hz sine wave
		int sr = 24000, n = 4800; // 0.20s
		short[] sine = new short[n];
		for (int i = 0; i < n; i++) sine[i] = (short) Math.round(16000.0 * Math.sin(2.0 * Math.PI * 440.0 * i / sr));
		byte[] encoded = AdxAudio.encodePcm(sine, sr);
		AdxAudio.Pcm dec = AdxAudio.decode(encoded);
		check(dec.sampleRate == sr && dec.channels == 1 && dec.sampleCount == n,
				"ADX encode->decode header matches (" + dec.sampleRate + " Hz, " + dec.sampleCount + " samples)");
		double sumSqErr = 0, sumSqSig = 0;
		for (int i = 0; i < n; i++) {
			int s = (dec.pcm16le[i * 2] & 0xFF) | (dec.pcm16le[i * 2 + 1] << 8);
			double d = s - sine[i];
			sumSqErr += d * d;
			sumSqSig += (double) sine[i] * sine[i];
		}
		double snrDb = 10.0 * Math.log10(sumSqSig / Math.max(1.0, sumSqErr));
		check(snrDb > 20.0, String.format("ADX encode->decode quality SNR = %.1f dB", snrDb));

		File game = new File(args.length > 0 ? args[0] : "D:\\PES 2013");
		if (Callnames.findDt0f(game) == null) {
			System.out.println("SKIP no dt0f.img at " + game.getPath());
			return;
		}
		// 2) Real dt0f.img Spanish catalog & Pass/Shot slots
		Callnames.Catalog es = Callnames.load(game, null, Callnames.LANGS[9]); // Spanish
		check(es.entries.size() > 2500, "Spanish callnames loaded (" + es.entries.size() + ")");
		Callnames.Entry messi = es.byId.get(7511);
		check(messi != null && "MESSI".equals(messi.name) && messi.passAdx() == 4895 && messi.shotAdx() == 7861,
				"Spanish Messi Pass=" + (messi != null ? messi.passAdx() : 0) + " Shot=" + (messi != null ? messi.shotAdx() : 0));

		byte[] adx = Callnames.readClip(game, null, es.lang, messi.passAdx());
		AdxAudio.Pcm pcm = AdxAudio.decode(adx);
		check(pcm.sampleRate >= 8000 && pcm.channels == 1 && pcm.sampleCount > 4000,
				String.format("Decoded Messi Pass ADX #%d: %d Hz, %.2fs", messi.passAdx(), pcm.sampleRate, pcm.durationSeconds()));

		// 3) Rebuild items 0, 1, 2 with a custom entry added
		List<Callnames.Entry> copy = new ArrayList<Callnames.Entry>(es.entries);
		copy.add(new Callnames.Entry(99999, "ZAMORANO TEST", new int[] { 3995, 0, 0, 3999, 0, 0 }));
		byte[][] items = Callnames.buildItems(copy);
		check(items[0].length == 4 + copy.size() * 8, "Rebuilt item 0 size exact");
		check(items[1].length == 4 + copy.size() * 88, "Rebuilt item 1 size exact");
		check(items[2].length == 112 && EditFile.s32(items[2], 27 * 4) == -1, "Rebuilt item 2 alphabet index valid");
		// Verify item 0 is sorted by callnameId ascending
		int prevId = -1;
		for (int i = 0; i < copy.size(); i++) {
			int id = EditFile.s32(items[0], 4 + i * 8);
			if (id < prevId) throw new AssertionError("Item 0 not sorted at " + i);
			prevId = id;
		}
		System.out.println("OK   Rebuilt item 0 sorted by callnameId ascending");
	}
}
