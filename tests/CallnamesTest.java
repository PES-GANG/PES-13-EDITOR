import editor.AdxAudio;
import editor.Callnames;
import java.io.File;

/** Verifies dt0f.img callname catalog loading and CRI ADX audio decoding on real PES 2013 files. */
public class CallnamesTest {
	private static void check(boolean cond, String msg) {
		if (!cond) throw new AssertionError("FAIL: " + msg);
		System.out.println("OK   " + msg);
	}

	public static void main(String[] args) throws Exception {
		File game = new File(args.length > 0 ? args[0] : "D:\\PES 2013");
		if (Callnames.findDt0f(game) == null) {
			System.out.println("SKIP no dt0f.img at " + game.getPath());
			return;
		}
		Callnames.Catalog es = Callnames.load(game, null, Callnames.LANGS[9]); // Spanish
		check(es.entries.size() > 2500, "Spanish callnames loaded (" + es.entries.size() + ")");
		Callnames.Entry messi = es.byId.get(7511);
		check(messi != null && "MESSI".equals(messi.name) && messi.adx.length >= 1,
				"Spanish Messi found: " + messi);
		byte[] adx = Callnames.readClip(game, null, es.lang, messi.adx[0]);
		AdxAudio.Pcm pcm = AdxAudio.decode(adx);
		check(pcm.sampleRate >= 8000 && pcm.channels == 1 && pcm.sampleCount > 4000,
				String.format("Decoded Messi ADX #%d: %d Hz, %.2fs (%d bytes PCM)",
						messi.adx[0], pcm.sampleRate, pcm.durationSeconds(), pcm.pcm16le.length));
		// Check audio is not silent
		int peak = 0;
		for (int i = 0; i + 1 < pcm.pcm16le.length; i += 2) {
			int s = (pcm.pcm16le[i] & 0xFF) | (pcm.pcm16le[i + 1] << 8);
			if (Math.abs(s) > peak) peak = Math.abs(s);
		}
		check(peak > 1000, "Decoded PCM has real audio signal (peak=" + peak + ")");
	}
}
