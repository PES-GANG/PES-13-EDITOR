import editor.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/** java -cp build/classes:build/tests Features003 <EDIT.bin> <GDB copy dir> : tactics, leagues, export/import, release, GDB maps. */
public class Features003 {
	static void check(boolean ok, String what) {
		System.out.println((ok ? "OK   " : "FAIL ") + what);
		if (!ok) failed = true;
	}
	static boolean failed;

	public static void main(String[] a) throws Exception {
		File tmp = File.createTempFile("edit", ".bin");
		Files.copy(new File(a[0]).toPath(), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		EditFile f = EditFile.load(tmp);
		byte[] orig = f.data.clone();

		// leagues
		Map<String, List<Team>> g = Leagues.load().arrange(f);
		int n = 0; for (List<Team> l : g.values()) n += l.size();
		check(n == f.teams.size(), "every team placed in a group (" + g.size() + " groups, " + n + " teams)");
		System.out.println("     groups: " + g.keySet());
		check(g.containsKey("South America") && g.get("South America").contains(f.teamById.get(47)), "Chile (47) is in South America");

		// tactics
		Team ire = f.teamById.get(1);
		Tactics t = new Tactics(ire);
		check(t.shape().equals("4-4-2"), "Ireland formation " + t.shape());
		check(t.position(3) == 4 && t.position(4) == 3, "Ireland slot 3 O SHEA RB (" + PlayerFields.POSITIONS[t.position(3)] + "), slot 4 S. WARD LB (" + PlayerFields.POSITIONS[t.position(4)] + ")");
		check(t.setPiece(6) == 10 && ire.player(10).getName().equals("ROBBIE KEANE"), "Ireland captain = slot 10 " + ire.player(10).getName());
		int shapes = 0; Map<String, Integer> cnt = new TreeMap<String, Integer>();
		for (Team x : f.teams) if (x.tacticsAdr >= 0) { String s = new Tactics(x).shape(); cnt.put(s, cnt.containsKey(s) ? cnt.get(s) + 1 : 1); }
		System.out.println("     formations in the file: " + cnt);
		t.setPosition(9, 45, 30);
		t.setPosition(9, 12); // SS
		t.setSlider(0, 80);
		t.setArrows(3, 1 << 4);
		Team wal = f.teamById.get(4);
		new Tactics(wal).copyFormation(new Tactics(f.teamById.get(32)));

		// release a starter: best sub takes his place
		Team arg = f.teamById.get(50);
		Player st = arg.player(9);
		int before = arg.size();
		TeamIO.release(f, st);
		check(arg.indexOf(st.getId()) < 0 && arg.size() == before - 1 && arg.player(9) != null, "released " + st.getName() + ", slot 9 now " + arg.player(9).getName());
		check(f.freeAgents().contains(st), "released player is a free agent");

		// export Ireland, import over Wales
		File team = File.createTempFile("ire", TeamIO.TEAM_EXT);
		TeamIO.exportTeam(ire, null, team);
		Map<Integer, String> otherBefore = new HashMap<Integer, String>();
		for (Team x : f.teams) if (x != wal) for (int i = 0; i < 32; i++) if (x.player(i) != null) otherBefore.put(x.id * 100 + i, x.player(i).getName() + x.player(i).get("attack"));
		String msg = TeamIO.importTeam(team, wal, null, true, true, true);
		System.out.println("     " + msg);
		check(wal.getName().equals("IRELAND") && wal.id == 4, "Wales slot now named " + wal.getName() + " and keeps id 4");
		check(wal.player(10).getName().equals("ROBBIE KEANE") && wal.player(10).getId() != ire.player(10).getId(), "imported Keane has another id " + wal.player(10).getId());
		int changedOther = 0;
		for (Team x : f.teams) if (x != wal) for (int i = 0; i < 32; i++) if (x.player(i) != null && !(x.player(i).getName() + x.player(i).get("attack")).equals(otherBefore.get(x.id * 100 + i))) changedOther++;
		check(changedOther == 0, "no other team changed (" + changedOther + ")");
		check(new Tactics(wal).shape().equals(new Tactics(ire).shape()), "Wales got Ireland's tactics");

		// player export/import
		File pf = File.createTempFile("player", TeamIO.PLAYER_EXT);
		Player messi = null; for (Player p : f.players) if (p.getName().equals("MESSI")) messi = p;
		TeamIO.exportPlayer(messi, null, pf);
		Player target = f.freeAgents().get(0);
		int tid = target.getId();
		TeamIO.importPlayer(pf, target, null);
		check(target.getName().equals("MESSI") && target.getId() == tid && f.s32(target.adr + 112) == tid, "player import keeps id " + tid);

		// save, reload, compare
		f.save(tmp, true);
		EditFile r = EditFile.load(tmp);
		Tactics rt = new Tactics(r.teamById.get(1));
		check(rt.depth(9) == 45 && rt.across(9) == 30 && rt.position(9) == 12 && rt.slider(0) == 80 && rt.arrows(3) == 16, "tactics survive save/reload");
		int diffs = 0; for (int i = 0; i < orig.length; i++) if (orig[i] != r.data[i]) diffs++;
		System.out.println("     bytes changed in total: " + diffs);
		// four blocks equal
		boolean eq = true; int base = r.teamById.get(1).tacticsAdr + Tactics.BLOCK;
		for (int k = 1; k < 4; k++) for (int i = 0; i < Tactics.BLOCK_SIZE; i++) eq &= r.data[base + k * Tactics.BLOCK_SIZE + i] == orig[base + k * Tactics.BLOCK_SIZE + i];
		check(eq, "only copy 1 of the formation was changed");

		// GDB
		if (a.length > 1) {
			Gdb gdb = new Gdb(new File(a[1]));
			String[] fh = gdb.face(43083);
			check(fh != null && fh[0].equals("Club\\EPL\\Chelsea\\McEachran_face.bin"), "faces map read: " + Arrays.toString(fh));
			gdb.setFace(messi.getId(), "Club\\EPL\\Chelsea\\Moses_face.bin", "");
			check(gdb.face(messi.getId())[0].endsWith("Moses_face.bin") && gdb.face(43083) != null, "faces map write keeps other lines");
			check("EPL\\Arsenal".equals(gdb.kitFolder(101)), "uni map: 101 -> " + gdb.kitFolder(101));
			gdb.setKitFolder(47, "National\\Chile");
			check("National\\Chile".equals(gdb.kitFolder(47)) && "EPL\\Arsenal".equals(gdb.kitFolder(101)), "uni map write");
			System.out.println(new String(Files.readAllBytes(new File(a[1], "faces/map.txt").toPath()), "UTF-8"));
		}
		System.out.println(failed ? "SOME CHECKS FAILED" : "ALL CHECKS PASSED");
	}
}
