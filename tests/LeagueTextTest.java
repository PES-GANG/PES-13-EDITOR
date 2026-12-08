import editor.Afs;
import editor.LeagueText;
import editor.TexContainer;
import java.io.File;

/** Verifies patching & restoring PES League / WE League strings in dt05_s.img and dt06.img (read-only). */
public class LeagueTextTest {
	private static void check(boolean cond, String msg) {
		if (!cond) throw new AssertionError("FAIL: " + msg);
		System.out.println("OK   " + msg);
	}

	public static void main(String[] args) throws Exception {
		File game = new File(args.length > 0 ? args[0] : "D:\\PES 2013");
		File dt05 = new File(new File(game, "img"), "dt05_s.img");
		File dt06 = new File(new File(game, "img"), "dt06.img");
		if (!dt05.isFile() || !dt06.isFile()) {
			System.out.println("SKIP no game folder at " + game.getPath());
			return;
		}
		// Table A: dt05_s.img #1 item 21 (PES League = 107, WE League = 248)
		Afs a5 = new Afs(dt05);
		byte[] raw1 = a5.raw(1);
		TexContainer c1 = TexContainer.parse(Afs.unpack(raw1));
		byte[] orig1 = c1.item(21);
		check("Liga PES".equals(LeagueText.findString(orig1, 107)), "dt05_s #1 orig id 107 = Liga PES");
		check("Liga WE".equals(LeagueText.findString(orig1, 248)), "dt05_s #1 orig id 248 = Liga WE");

		byte[] p1 = LeagueText.patchStringTable(orig1, new int[] { 248, 152 }, "Liga de Primera", null);
		byte[] p2 = LeagueText.patchStringTable(p1, new int[] { 107 }, "Ascenso Caixun", null);
		c1.replace(21, p2);
		TexContainer r1 = TexContainer.parse(Afs.unpack(Afs.repackLike(raw1, c1.data)));
		check(r1 != null && r1.count() == c1.count(), "dt05_s #1 container round-trip intact");
		byte[] rt = r1.item(21);
		check("Ascenso Caixun".equals(LeagueText.findString(rt, 107)), "dt05_s #1 patched id 107 = Ascenso Caixun");
		check("Liga de Primera".equals(LeagueText.findString(rt, 248)), "dt05_s #1 preserved id 248 = Liga de Primera");
		check("Liga inglesa".equals(LeagueText.findString(rt, 105)), "dt05_s #1 untouched id 105 = Liga inglesa");

		// Reset PES League only, preserving WE League
		byte[] reset = LeagueText.patchStringTable(rt, new int[] { 107 }, "", orig1);
		check("Liga PES".equals(LeagueText.findString(reset, 107)), "dt05_s #1 reset id 107 = Liga PES");
		check("Liga de Primera".equals(LeagueText.findString(reset, 248)), "dt05_s #1 reset preserved id 248 = Liga de Primera");

		// Table B: dt06.img #11 item 0 (PES League = 100, WE League = 111)
		Afs a6 = new Afs(dt06);
		byte[] raw11 = a6.raw(11);
		TexContainer c11 = TexContainer.parse(Afs.unpack(raw11));
		byte[] orig11 = c11.item(0);
		check("Liga PES".equals(LeagueText.findString(orig11, 100)), "dt06 #11 orig id 100 = Liga PES");
		byte[] q = LeagueText.patchStringTable(orig11, new int[] { 100 }, "Ascenso Caixun", null);
		c11.replace(0, q);
		TexContainer r11 = TexContainer.parse(Afs.unpack(Afs.repackLike(raw11, c11.data)));
		check("Ascenso Caixun".equals(LeagueText.findString(r11.item(0), 100)), "dt06 #11 patched id 100 = Ascenso Caixun");
	}
}
