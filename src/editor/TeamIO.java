package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Export / import of a team (.pes13team) or a player (.pes13player): zip files with the raw EDIT.bin
 * records (see docs/03 "Exportar e importar") plus, when the kitserver GDB is known, face/hair BINs and kits.
 * Ids are never copied: the records keep the ids of the team and players they are imported into.
 */
public class TeamIO {
	public static final String TEAM_EXT = ".pes13team", PLAYER_EXT = ".pes13player";

	// ---------------------------------------------------------------- players
	public static void exportPlayer(Player p, Gdb gdb, File dest) throws IOException {
		Map<String, byte[]> e = new LinkedHashMap<String, byte[]>();
		e.put("info.txt", ("PES Editor 2013 AIo player\nname=" + p.getName() + "\nid=" + p.getId() + "\n").getBytes(StandardCharsets.UTF_8));
		e.put("player.bin", slice(p.file.data, p.adr, EditFile.PLAYER_SIZE));
		addFace(e, "", p.getId(), gdb);
		writeZip(dest, e);
	}

	/** Returns a short report. */
	public static String importPlayer(File src, Player into, Gdb gdb) throws IOException {
		Map<String, byte[]> e = readZip(src);
		byte[] rec = e.get("player.bin");
		if (rec == null || rec.length != EditFile.PLAYER_SIZE) throw new IOException("Not a PES 2013 player file.");
		copyPlayerRecord(rec, into);
		String face = putFace(e, "", into.getId(), gdb);
		into.file.setModified();
		return into.getName() + " imported" + face + ".";
	}

	static void copyPlayerRecord(byte[] rec, Player into) {
		byte[] d = into.file.data;
		int id = into.getId();
		System.arraycopy(rec, 0, d, into.adr, EditFile.PLAYER_SIZE);
		into.file.put32(into.adr, id);
		into.file.put32(into.adr + 112, id);
	}

	private static void addFace(Map<String, byte[]> e, String prefix, int pid, Gdb gdb) throws IOException {
		if (gdb == null) return;
		String[] fh = gdb.face(pid);
		if (fh == null) return;
		for (int k = 0; k < 2; k++) {
			File f = gdb.faceFile(fh[k]);
			if (f != null && f.isFile()) e.put(prefix + (k == 0 ? "face/" : "hair/") + f.getName(), Files.readAllBytes(f.toPath()));
		}
	}

	private static String putFace(Map<String, byte[]> e, String prefix, int pid, Gdb gdb) throws IOException {
		String[] rel = new String[2];
		boolean any = false;
		for (Map.Entry<String, byte[]> en : e.entrySet()) {
			for (int k = 0; k < 2; k++) {
				String dir = prefix + (k == 0 ? "face/" : "hair/");
				if (en.getKey().startsWith(dir) && en.getKey().length() > dir.length()) {
					any = true;
					if (gdb != null) {
						File tmp = new File(System.getProperty("java.io.tmpdir"), en.getKey().substring(dir.length()));
						Files.write(tmp.toPath(), en.getValue());
						rel[k] = gdb.importFace(tmp);
						tmp.delete();
					}
				}
			}
		}
		if (!any) return "";
		if (gdb == null) return " (its face/hair were not installed: set the game folder in Tools first)";
		String[] old = gdb.face(pid);
		gdb.setFace(pid, rel[0] != null ? rel[0] : old == null ? "" : old[0], rel[1] != null ? rel[1] : old == null ? "" : old[1]);
		return " with face/hair (GDB)";
	}

	// ---------------------------------------------------------------- teams
	public static void exportTeam(Team t, Gdb gdb, File dest) throws IOException {
		EditFile f = t.file;
		Map<String, byte[]> e = new LinkedHashMap<String, byte[]>();
		StringBuilder info = new StringBuilder("PES Editor 2013 AIo team\nname=" + t.getName() + "\nid=" + t.id + "\n");
		if (t.nameAdr >= 0) e.put("names.bin", slice(f.data, t.nameAdr, EditFile.TEAM_NAMES_SIZE));
		e.put("squad.bin", slice(f.data, t.squadAdr, EditFile.SQUAD_SIZE));
		if (t.kitAdr >= 0) e.put("kits.bin", slice(f.data, t.kitAdr, EditFile.KIT_SIZE));
		if (t.tacticsAdr >= 0) e.put("tactics.bin", slice(f.data, t.tacticsAdr, EditFile.TACTICS_SIZE));
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			Player p = t.player(i);
			if (p == null) continue;
			e.put("players/" + i + ".bin", slice(f.data, p.adr, EditFile.PLAYER_SIZE));
			addFace(e, "players/" + i + "/", p.getId(), gdb);
			info.append("player").append(i).append('=').append(p.getName()).append('\n');
		}
		EditEmblems ee = new EditEmblems(f);
		int slot = ee.slotOf(t);
		if (slot >= 0) e.put("emblem.bin", slice(f.data, EditEmblems.adr(slot), EditEmblems.BYTES));
		if (gdb != null) {
			File kd = gdb.kitDir(t.id);
			if (kd != null && kd.isDirectory()) addDir(e, "uni/", kd);
		}
		e.put("info.txt", info.toString().getBytes(StandardCharsets.UTF_8));
		writeZip(dest, e);
	}

	/** Teams other than t that the player is in. */
	private static boolean inOtherTeam(EditFile f, Player p, Team t) {
		for (Team o : f.teams) {
			if (o != t && o.indexOf(p.getId()) >= 0) return true;
		}
		return false;
	}

	/**
	 * Imports a team over t. Each imported player goes into the record of the player that is in the same
	 * squad slot of t; when that slot is empty, or its player also plays for another team, a free agent's
	 * record is used instead (the lowest-rated free agents first), so no other team changes.
	 */
	public static String importTeam(File src, Team t, Gdb gdb, boolean names, boolean kits, boolean tactics) throws IOException {
		EditFile f = t.file;
		Map<String, byte[]> e = readZip(src);
		byte[] squad = e.get("squad.bin");
		if (squad == null || squad.length != EditFile.SQUAD_SIZE) throw new IOException("Not a PES 2013 team file.");
		List<Integer> slots = new ArrayList<Integer>();
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			byte[] r = e.get("players/" + i + ".bin");
			if (r != null && r.length == EditFile.PLAYER_SIZE) slots.add(i);
		}
		// which record each imported player goes into
		List<Player> free = f.freeAgents();
		Collections.sort(free, new Comparator<Player>() {
			public int compare(Player a, Player b) {
				return a.rating() - b.rating();
			}
		});
		Set<Player> used = new HashSet<Player>();
		List<Player> targets = new ArrayList<Player>();
		int fromFree = 0;
		for (int k = 0; k < slots.size(); k++) {
			Player cur = t.player(k);
			if (cur != null && !inOtherTeam(f, cur, t) && !used.contains(cur)) {
				targets.add(cur);
				used.add(cur);
				continue;
			}
			Player fa = null;
			for (Player p : free) {
				if (!used.contains(p)) {
					fa = p;
					break;
				}
			}
			if (fa == null) throw new IOException("There are not enough free agents to take the imported players. Release some players first.");
			targets.add(fa);
			used.add(fa);
			fromFree++;
		}
		for (int k = 0; k < slots.size(); k++) {
			Player p = targets.get(k);
			copyPlayerRecord(e.get("players/" + slots.get(k) + ".bin"), p);
			putFace(e, "players/" + slots.get(k) + "/", p.getId(), gdb);
		}
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			int pid = i < targets.size() ? targets.get(i).getId() : 0;
			f.put32(t.squadAdr + 4 + 4 * i, pid);
			int num = i < slots.size() ? squad[132 + slots.get(i)] & 0xFF : 0;
			f.put8(t.squadAdr + 132 + i, num);
		}
		if (names && t.nameAdr >= 0 && e.get("names.bin") != null) {
			copyExcept(e.get("names.bin"), f.data, t.nameAdr, new int[][] { { 1444, 4 }, { 1456, 4 } });
		}
		byte[] emb = e.get("emblem.bin");
		if (names && t.nameAdr >= 0 && emb != null && emb.length == EditEmblems.BYTES) {
			EditEmblems ee = new EditEmblems(f);
			int s = ee.slotOf(t);
			if (s < 0 || ee.users(s).size() > 1) s = ee.freeSlot();
			if (s >= 0) {
				System.arraycopy(emb, 0, f.data, EditEmblems.adr(s), emb.length);
				ee.setRef(t, EditEmblems.FLAG | s);
			}
		}
		if (kits && t.kitAdr >= 0 && e.get("kits.bin") != null) {
			copyExcept(e.get("kits.bin"), f.data, t.kitAdr, new int[][] { { 0, 4 } });
		}
		if (tactics && t.tacticsAdr >= 0 && e.get("tactics.bin") != null) {
			copyExcept(e.get("tactics.bin"), f.data, t.tacticsAdr, new int[][] { { 0, 2 } });
		}
		String kitNote = "";
		if (gdb != null && kits) {
			boolean hasUni = false;
			for (String k : e.keySet()) hasUni |= k.startsWith("uni/");
			if (hasUni) {
				File kd = gdb.kitDir(t.id);
				if (kd == null) {
					String folder = "Imported\\" + safe(t.getName()) + "_" + t.id;
					gdb.setKitFolder(t.id, folder);
					kd = gdb.kitDir(t.id);
				}
				for (Map.Entry<String, byte[]> en : e.entrySet()) {
					if (!en.getKey().startsWith("uni/") || en.getKey().endsWith("/")) continue;
					File out = new File(kd, en.getKey().substring(4).replace('/', File.separatorChar));
					out.getParentFile().mkdirs();
					if (out.exists()) Gdb.backup(out);
					Files.write(out.toPath(), en.getValue());
				}
				kitNote = "\nGDB kits copied to " + kd.getPath();
			}
		}
		f.setModified();
		return slots.size() + " players imported into " + t.getName()
				+ (fromFree > 0 ? " (" + fromFree + " of them in free agents' records)" : "") + "." + kitNote;
	}

	private static String safe(String s) {
		return s.replaceAll("[^A-Za-z0-9 _.-]", "_").trim();
	}

	private static void copyExcept(byte[] src, byte[] dst, int at, int[][] keep) {
		byte[] old = slice(dst, at, src.length);
		System.arraycopy(src, 0, dst, at, src.length);
		for (int[] k : keep) System.arraycopy(old, k[0], dst, at + k[0], k[1]);
	}

	// ---------------------------------------------------------------- release
	/**
	 * Takes a player out of every team (he becomes a free agent). When he was a starter, the best
	 * substitute for that position takes his place, as in PES 6 AIo.
	 */
	public static void release(EditFile f, Player p) {
		for (Team t : new ArrayList<Team>(f.teamsOf(p))) {
			int s = t.indexOf(p.getId());
			if (s < 0) continue;
			if (s < 11) {
				int pos = t.tacticsAdr >= 0 ? new Tactics(t).position(s) : p.get("regPos");
				int best = -1, bestScore = -1;
				for (int i = 11; i < EditFile.SQUAD_MAX; i++) {
					Player q = t.player(i);
					if (q == null) continue;
					int score = q.rating() + (q.get("regPos") == pos ? 200 : q.canPlay(pos) ? 100 : 0);
					if (score > bestScore) {
						bestScore = score;
						best = i;
					}
				}
				if (best >= 0) {
					t.swapSlots(s, best);
					s = best;
				}
			}
			t.remove(p);
		}
		f.setModified();
	}

	// ---------------------------------------------------------------- zip
	static byte[] slice(byte[] d, int at, int n) {
		byte[] b = new byte[n];
		System.arraycopy(d, at, b, 0, n);
		return b;
	}

	private static void addDir(Map<String, byte[]> e, String prefix, File dir) throws IOException {
		File[] fs = dir.listFiles();
		if (fs == null) return;
		for (File x : fs) {
			if (x.isDirectory()) addDir(e, prefix + x.getName() + "/", x);
			else if (!x.getName().contains(".bak-")) e.put(prefix + x.getName(), Files.readAllBytes(x.toPath()));
		}
	}

	static void writeZip(File dest, Map<String, byte[]> e) throws IOException {
		ZipOutputStream z = new ZipOutputStream(new FileOutputStream(dest));
		try {
			for (Map.Entry<String, byte[]> en : e.entrySet()) {
				z.putNextEntry(new ZipEntry(en.getKey()));
				z.write(en.getValue());
				z.closeEntry();
			}
		} finally {
			z.close();
		}
	}

	static Map<String, byte[]> readZip(File src) throws IOException {
		Map<String, byte[]> e = new LinkedHashMap<String, byte[]>();
		ZipInputStream z = new ZipInputStream(new FileInputStream(src));
		try {
			ZipEntry en;
			byte[] buf = new byte[65536];
			while ((en = z.getNextEntry()) != null) {
				if (en.isDirectory() || en.getName().contains("..")) continue;
				ByteArrayOutputStream bo = new ByteArrayOutputStream();
				int n;
				while ((n = z.read(buf)) > 0) bo.write(buf, 0, n);
				e.put(en.getName(), bo.toByteArray());
			}
		} catch (IOException ex) {
			throw new IOException("Not a valid file: " + ex.getMessage());
		} finally {
			z.close();
		}
		return e;
	}
}
