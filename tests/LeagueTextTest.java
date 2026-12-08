import editor.Afs;
import editor.EditFile;
import editor.LeagueData;
import editor.LeagueText;
import editor.TexContainer;
import java.io.File;

/**
 * Verifies:
 * 1) EDIT.bin license flag (+186) cleared on rename and restored on reset (Master League support).
 * 2) Patching & restoring PES League, WE League, international cups, and Other European Teams.
 * 3) Vanilla in-place zlib-9 fit in real dt05_s.img (6/6) and dt06.img (36/36) (read-only).
 */
public class LeagueTextTest {
	private static void check(boolean cond, String msg) {
		if (!cond) throw new AssertionError("FAIL: " + msg);
		System.out.println("OK   " + msg);
	}

	public static void main(String[] args) throws Exception {
		// 1) EDIT.bin byte +186 license flag test (in-memory)
		EditFile ef = new EditFile();
		ef.data = new byte[EditFile.EDIT_LENGTH];
		LeagueData ld = new LeagueData(ef);
		LeagueData.Entry bbva = LeagueData.ENTRIES[4]; // Liga BBVA (editIndex 10, licensed by default)
		int adr = LeagueData.COMP_OFFSET + bbva.editIndex * LeagueData.COMP_SIZE;
		ef.data[adr + 186] = 1;
		ld.setName(bbva, "LaLiga EA Sports");
		check(ef.data[adr + 186] == 0, "EDIT.bin licensed league clears byte +186 on rename");
		check((ef.data[adr + 191] & 0x03) == 0x03, "EDIT.bin sets edited flags +191 = 0x03");
		ld.setName(bbva, "");
		check(ef.data[adr + 186] == 1, "EDIT.bin restores byte +186 = 1 on reset");
		check((ef.data[adr + 191] & 0x03) == 0, "EDIT.bin clears edited flags +191 bits 0-1");

		// All 23 EDIT.bin competitions + Other European Teams + KONAMI Cup + South American Championship are mapped
		int mapped = 0;
		for (LeagueData.Entry e : LeagueData.ENTRIES) {
			if (LeagueText.supported(e)) mapped++;
		}
		check(mapped == 26, "All 26 mapped competitions supported (" + mapped + ")");

		File game = new File(args.length > 0 ? args[0] : "D:\\PES 2013");
		File dt05 = new File(new File(game, "img"), "dt05_s.img");
		File dt06 = new File(new File(game, "img"), "dt06.img");
		if (!dt05.isFile() || !dt06.isFile()) {
			System.out.println("SKIP no game folder at " + game.getPath());
			return;
		}

		// 2) Patching & vanilla in-place fit on dt05_s.img (6 entries)
		Afs a5 = new Afs(dt05);
		int[][] dt05Targets = { { 1, 21, 0 }, { 9, 0, 0 }, { 12, 21, 0 }, { 20, 0, 0 }, { 8, 187, 1 }, { 19, 187, 1 } };
		for (int[] t : dt05Targets) {
			byte[] raw = a5.raw(t[0]);
			TexContainer c = TexContainer.parse(Afs.unpack(raw));
			byte[] orig = c.item(t[1]);
			int[] pesIds = t[2] == 0 ? new int[] { 107 } : new int[] { 100 };
			int[] weIds = t[2] == 0 ? new int[] { 248, 152 } : new int[] { 111, 99 };
			byte[] p1 = LeagueText.patchStringTable(orig, weIds, "Liga de Primera", null);
			byte[] p2 = LeagueText.patchStringTable(p1, pesIds, "Ascenso Caixun", null);
			c.replace(t[1], p2);
			byte[] packed9 = LeagueText.packLikeLevel9(raw, c.data);
			long avail = a5.availableInPlace(t[0]);
			check(packed9.length <= avail, "dt05_s #" + t[0] + " vanilla in-place fit (" + packed9.length + " <= " + avail + " B)");
			TexContainer rt = TexContainer.parse(Afs.unpack(packed9));
			check("Ascenso Caixun".equals(LeagueText.findString(rt.item(t[1]), pesIds[0])), "dt05_s #" + t[0] + " round-trip PES League");
			check("Liga de Primera".equals(LeagueText.findString(rt.item(t[1]), weIds[0])), "dt05_s #" + t[0] + " round-trip WE League");
		}

		// 3) Vanilla in-place fit on dt06.img (entries 1..36) + Other European Teams (item 1 id 324)
		Afs a6 = new Afs(dt06);
		for (int entry = 1; entry <= 36; entry++) {
			byte[] raw = a6.raw(entry);
			TexContainer c = TexContainer.parse(Afs.unpack(raw));
			byte[] p = LeagueText.patchStringTable(c.item(0), new int[] { 100 }, "Ascenso Caixun", null);
			c.replace(0, p);
			byte[] packed9 = LeagueText.packLikeLevel9(raw, c.data);
			long avail = a6.availableInPlace(entry);
			if (packed9.length > avail) throw new AssertionError("FAIL: dt06 #" + entry + " overflow " + packed9.length + " > " + avail);
		}
		System.out.println("OK   dt06 #1..36 all 36 entries fit in-place with zlib-9");

		TexContainer c4 = TexContainer.parse(Afs.unpack(a6.raw(4)));
		byte[] oe = LeagueText.patchStringTable(c4.item(1), new int[] { 324 }, "Rest of Europe", null);
		check("Rest of Europe".equals(LeagueText.findString(oe, 324)), "dt06 #4 item 1 id 324 Other European Teams patched");
	}
}
