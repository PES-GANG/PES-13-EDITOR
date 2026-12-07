package editor;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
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

import javax.imageio.ImageIO;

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
		e.put("player.bin", slice(p.buf(), p.adr, EditFile.PLAYER_SIZE));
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
		into.markModified();
		return into.getName() + " imported" + face + ".";
	}

	/** True when a 228-byte player record has no 3D appearance data (bytes 166..215 all zero, e.g. from OTPE). */
	static boolean hasEmptyAppearance(byte[] rec) {
		if (rec == null || rec.length < EditFile.PLAYER_SIZE) return true;
		for (int i = 166; i < 216; i++) {
			if (rec[i] != 0) return false;
		}
		return true;
	}

	/** Copies valid 3D appearance (bytes 166..215 + stdFace bit 5 of byte 218) from a template record. */
	static void applyTemplateAppearance(byte[] rec, byte[] tplBuf, int tplAdr) {
		System.arraycopy(tplBuf, tplAdr + 166, rec, 166, 50);
		rec[218] = (byte) ((rec[218] & ~0x20) | (tplBuf[tplAdr + 218] & 0x20));
	}

	static void copyPlayerRecord(byte[] rec, Player into) {
		byte[] d = into.buf();
		int id = into.getId();
		boolean preserveApp = hasEmptyAppearance(rec);
		byte[] oldApp = null;
		int oldStdFace = 0;
		if (preserveApp) {
			oldApp = slice(d, into.adr + 166, 50);
			oldStdFace = d[into.adr + 218] & 0x20;
		}
		System.arraycopy(rec, 0, d, into.adr, EditFile.PLAYER_SIZE);
		if (preserveApp) {
			System.arraycopy(oldApp, 0, d, into.adr + 166, 50);
			d[into.adr + 218] = (byte) ((d[into.adr + 218] & ~0x20) | oldStdFace);
		}
		EditFile.put32(d, into.adr, id);
		EditFile.put32(d, into.adr + 112, id);
		into.markModified();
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
		exportTeam(t, null, gdb, null, dest);
	}

	public static void exportTeam(Team t, File game, Gdb gdb, EmblemPack ep, File dest) throws IOException {
		EditFile f = t.file;
		Map<String, byte[]> e = new LinkedHashMap<String, byte[]>();
		StringBuilder info = new StringBuilder("format=pes13team\nversion=2\nname=" + t.getName() + "\nshort=" + t.getShortName()
				+ "\nid=" + t.id + "\nlibertadores=" + t.isLibertadores() + "\nkitBase=" + t.getKitTextureBase() + "\n");
		if (t.nameAdr >= 0) e.put("names.bin", slice(t.nameBuf(), t.nameAdr, EditFile.TEAM_NAMES_SIZE));
		e.put("squad.bin", slice(t.squadBuf(), t.squadAdr, EditFile.SQUAD_SIZE));
		if (t.kitAdr >= 0) e.put("kits.bin", slice(t.kitBuf(), t.kitAdr, EditFile.KIT_SIZE));
		if (t.tacticsAdr >= 0) {
			if (t.isLibertadores()) e.put("tactics132.bin", slice(t.tacticsBuf(), t.tacticsAdr, SpecialTeams.TACTICS_SIZE));
			else e.put("tactics.bin", slice(t.tacticsBuf(), t.tacticsAdr, EditFile.TACTICS_SIZE));
		}
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			Player p = t.player(i);
			if (p == null) continue;
			e.put("players/" + i + ".bin", slice(p.buf(), p.adr, EditFile.PLAYER_SIZE));
			addFace(e, "players/" + i + "/", p.getId(), gdb);
			info.append("player").append(i).append('=').append(p.getName()).append('\n');
		}
		// Emblem: export both emblem.bin (if EDIT.bin edited emblem) and universal emblem.png
		EditEmblems ee = new EditEmblems(f);
		int slot = ee.slotOf(t);
		if (slot >= 0) {
			e.put("emblem.bin", slice(f.data, EditEmblems.adr(slot), EditEmblems.BYTES));
			e.put("emblem.png", toPng(ee.image(slot)));
		} else if (ep != null) {
			int k = ep.emblemItem(ee.gameEmblemOf(t));
			if (k >= 0) {
				BufferedImage im = ep.image(k);
				if (im != null) e.put("emblem.png", toPng(im));
			}
		}
		// Game kit textures from dt0c.img (kits/gk.png, kits/home.png, kits/away.png)
		if (game != null && t.hasKits()) {
			GameKits gk = new GameKits(game);
			int base = gk.baseOf(t);
			if (GameKits.hasKit(base)) {
				String[] names = { "kits/home.png", "kits/away.png", "kits/gk.png" };
				int[] kinds = { GameKits.HOME, GameKits.AWAY, GameKits.GK };
				for (int k = 0; k < kinds.length; k++) {
					try {
						BufferedImage im = gk.exportImage(base, kinds[k]);
						if (im != null) e.put(names[k], toPng(im));
					} catch (IOException ex) {
						// skip missing texture
					}
				}
			}
		}
		// GDB kits (uni/)
		if (gdb != null) {
			File kd = gdb.kitDir(t.id);
			if (kd != null && kd.isDirectory()) addDir(e, "uni/", kd);
		}
		e.put("info.txt", info.toString().getBytes(StandardCharsets.UTF_8));
		writeZip(dest, e);
	}

	private static byte[] toPng(BufferedImage im) throws IOException {
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		ImageIO.write(im, "png", bo);
		return bo.toByteArray();
	}

	private static BufferedImage fromPng(byte[] b) throws IOException {
		if (b == null) return null;
		return ImageIO.read(new ByteArrayInputStream(b));
	}

	/**
	 * Decodes a team emblem from a .pes13team zip:
	 * 1) emblem.png (standard PNG)
	 * 2) emblem.bin as raw 49,152-byte EDIT.bin emblem (128x128 RGBA 6-bit)
	 * 3) emblem.bin as WE00 or WESYS-compressed WE00 texture (from dt04 #77 / dt0f #2739)
	 */
	static BufferedImage decodeEmblem(Map<String, byte[]> e) throws IOException {
		byte[] png = e.get("emblem.png");
		if (png != null) {
			BufferedImage im = fromPng(png);
			if (im != null) return im;
		}
		byte[] bin = e.get("emblem.bin");
		if (bin != null) {
			BufferedImage im = decodeEmblemBin(bin);
			if (im != null) return im;
		}
		for (Map.Entry<String, byte[]> en : e.entrySet()) {
			String k = en.getKey().toLowerCase();
			if (k.startsWith("emblem") || k.startsWith("logo")) {
				if (k.endsWith(".png")) {
					BufferedImage im = fromPng(en.getValue());
					if (im != null) return im;
				} else if (k.endsWith(".bin")) {
					BufferedImage im = decodeEmblemBin(en.getValue());
					if (im != null) return im;
				}
			}
		}
		return null;
	}

	static BufferedImage decodeEmblemBin(byte[] bin) throws IOException {
		if (bin == null || bin.length == 0) return null;
		if (bin.length == EditEmblems.BYTES) return EditEmblems.decodeRaw(bin, 0);
		// Try WESYS / WE00 texture
		try {
			byte[] u = Afs.unpack(bin);
			if (u.length >= 16 && u[0] == 'W' && u[1] == 'E' && u[2] == '0' && u[3] == '0') {
				return WeImage.decode(u);
			}
		} catch (Exception ex) {
			// not WE00
		}
		// Fallback: maybe it is a PNG saved with .bin extension
		try {
			BufferedImage im = fromPng(bin);
			if (im != null) return im;
		} catch (Exception ex) {
			// ignore
		}
		return null;
	}

	/** Teams other than t that the player is in. */
	private static boolean inOtherTeam(EditFile f, Player p, Team t) {
		for (Team o : f.teams) {
			if (o != t && o.indexOf(p.getId()) >= 0) return true;
		}
		return false;
	}

	public static String importTeam(File src, Team t, Gdb gdb, boolean names, boolean kits, boolean tactics) throws IOException {
		return importTeam(src, t, null, gdb, null, names, names, kits, tactics, false);
	}

	/**
	 * Imports a team over t. Each imported player goes into the record of the player that is in the same
	 * squad slot of t; when that slot is empty, or its player also plays for another team, a free agent's
	 * record is used instead (the lowest-rated free agents first), so no other team changes.
	 * Supports names + supporter colours (names.bin), emblem/logo (emblem.png or emblem.bin),
	 * kit colours (kits.bin), game kit textures (kits/gk.png, home.png, away.png), GDB kits (uni/), and tactics.
	 */
	public static String importTeam(File src, Team t, File game, Gdb gdb, EmblemPack ep, boolean names,
			boolean emblem, boolean kits, boolean tactics, boolean directImgAllowed) throws IOException {
		EditFile f = t.file;
		Map<String, byte[]> e = readZip(src);
		byte[] squad = e.get("squad.bin");
		if (squad == null || squad.length != EditFile.SQUAD_SIZE) throw new IOException("Not a PES 2013 team file.");
		List<Integer> slots = new ArrayList<Integer>();
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			byte[] r = e.get("players/" + i + ".bin");
			if (r != null && r.length == EditFile.PLAYER_SIZE) slots.add(i);
		}
		// Find a valid template player for 3D appearance in case new players have empty appearance bytes (166..215)
		Player appTpl = t.player(0);
		if (appTpl == null && t.isLibertadores() && !t.special.playerList.isEmpty()) appTpl = t.special.playerList.get(0);
		if (appTpl == null && !f.players.isEmpty()) appTpl = f.players.get(0);

		// Replace existing squad players in-place; only create new player slots when the imported squad has more players.
		Set<Player> used = new HashSet<Player>();
		List<Player> targets = new ArrayList<Player>();
		int created = 0;
		for (int k = 0; k < slots.size(); k++) {
			byte[] rec = e.get("players/" + slots.get(k) + ".bin");
			Player cur = t.player(k);
			if (cur != null && !used.contains(cur)) {
				if (t.isLibertadores()) cur = t.special.ensurePlayer(cur);
				else if (cur.isLibertadores()) cur = f.ensurePlayer(cur);
				copyPlayerRecord(rec, cur);
				targets.add(cur);
				used.add(cur);
			} else {
				byte[] recUse = rec;
				if (hasEmptyAppearance(rec) && appTpl != null) {
					recUse = rec.clone();
					applyTemplateAppearance(recUse, appTpl.buf(), appTpl.adr);
				}
				Player added;
				if (t.isLibertadores()) {
					added = t.special.createPlayer(f, recUse, f.nextFreePlayerId());
				} else {
					added = f.createPlayer(recUse);
					if (added == null) {
						// Only if all 12,000 EDIT.bin slots are full, fall back to a free agent
						for (Player fa : f.freeAgents()) {
							if (!fa.isLibertadores() && !used.contains(fa)) {
								copyPlayerRecord(recUse, fa);
								added = fa;
								break;
							}
						}
					}
				}
				if (added == null) throw new IOException("All 12,000 player slots in EDIT.bin are full.");
				targets.add(added);
				used.add(added);
				created++;
			}
			putFace(e, "players/" + slots.get(k) + "/", targets.get(k).getId(), gdb);
		}
		byte[] sqBuf = t.squadBuf();
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			int pid = i < targets.size() ? targets.get(i).getId() : 0;
			EditFile.put32(sqBuf, t.squadAdr + 4 + 4 * i, pid);
			int num = i < slots.size() ? squad[132 + slots.get(i)] & 0xFF : t.isLibertadores() ? 0xFF : 0;
			EditFile.put8(sqBuf, t.squadAdr + 132 + i, num);
		}
		t.markSquadModified();
		if (names && t.nameAdr >= 0 && e.get("names.bin") != null) {
			byte[] nm = e.get("names.bin");
			boolean noColors = true; // converted teams carry zeros in 1448..1455: keep the target's values
			for (int i = 1448; i < 1456 && i < nm.length; i++) noColors &= nm[i] == 0;
			copyExcept(nm, t.nameBuf(), t.nameAdr, noColors ? new int[][] { { 1444, 4 }, { 1448, 8 }, { 1456, 4 } }
					: new int[][] { { 1444, 4 }, { 1456, 4 } });
			t.markNameModified();
		}
		StringBuilder notes = new StringBuilder();
		if (emblem) {
			BufferedImage im = decodeEmblem(e);
			if (im != null) {
				EditEmblems ee = new EditEmblems(f);
				if (ep != null && (ep.afs2fs.available() || directImgAllowed)) {
					// Preferred path (works for both EDIT.bin and Libertadores teams; avoids EDIT.bin X bug)
					int targetId = t.id;
					if (!t.isLibertadores() && ee.slotOf(t) >= 0) ee.removeFrom(t);
					else if (t.nameAdr >= 0) ee.setRef(t, targetId);
					if (ep.afs2fs.available()) {
						File out = ep.setEmblem(targetId, im);
						notes.append("\nEmblem written via afs2fs: ").append(out.getName());
					} else {
						try {
							ep.setEmblemDirect(targetId, im);
							notes.append("\nEmblem written directly to ").append(ep.img).append(" (backup saved).");
						} catch (java.io.IOException x) {
							notes.append("\nEmblem not written: ").append(x.getMessage());
						}
					}
				} else if (!t.isLibertadores() && t.nameAdr >= 0) {
					int s = ee.importFor(t, im);
					if (s >= 0) notes.append("\nEmblem imported into EDIT.bin slot ").append(s).append('.');
					else notes.append("\nEmblem skipped (all 50 EDIT.bin slots full and no game emblem pack available).");
				} else {
					notes.append("\nEmblem skipped (needs Game folder with Kitserver afs2fs or direct .img permission).");
				}
			}
		}
		if (kits && t.kitAdr >= 0 && e.get("kits.bin") != null) {
			copyExcept(e.get("kits.bin"), t.kitBuf(), t.kitAdr, new int[][] { { 0, 4 } });
			t.markKitModified();
		}
		if (kits && game != null && t.hasKits()) {
			String[] kNames = { "kits/home.png", "kits/away.png", "kits/gk.png" };
			int[] kKinds = { GameKits.HOME, GameKits.AWAY, GameKits.GK };
			boolean anyKitPng = false;
			for (String kn : kNames) if (e.containsKey(kn)) anyKitPng = true;
			if (anyKitPng) {
				GameKits gk = new GameKits(game);
				int base = gk.baseOf(t);
				if (GameKits.hasKit(base)) {
					int done = 0;
					for (int k = 0; k < kKinds.length; k++) {
						BufferedImage im = fromPng(e.get(kNames[k]));
						if (im == null) continue;
						if (gk.canWrite()) {
							gk.set(base, kKinds[k], im);
							done++;
						} else if (directImgAllowed) {
							gk.setDirect(base, kKinds[k], im);
							done++;
						}
					}
					if (done > 0) {
						notes.append("\n").append(done).append(" game kit texture(s) imported (")
								.append(gk.canWrite() ? "afs2fs" : "direct dt0c.img with backup").append(").");
					} else {
						notes.append("\nGame kit PNGs skipped (needs Kitserver afs2fs or direct .img permission).");
					}
				} else {
					notes.append("\nGame kit PNGs skipped (target team has no licensed dt0c.img kit slot).");
				}
			}
		}
		if (tactics && t.tacticsAdr >= 0) {
			byte[] tac2756 = e.get("tactics.bin");
			byte[] tac132 = e.get("tactics132.bin");
			if (!t.isLibertadores() && tac2756 != null && tac2756.length == EditFile.TACTICS_SIZE) {
				copyExcept(tac2756, t.tacticsBuf(), t.tacticsAdr, new int[][] { { 0, 2 } });
				t.markTacticsModified();
			} else if (t.isLibertadores() && tac132 != null && tac132.length == SpecialTeams.TACTICS_SIZE) {
				copyExcept(tac132, t.tacticsBuf(), t.tacticsAdr, new int[][] { { 0, 2 } });
				t.markTacticsModified();
			} else if (t.isLibertadores() && tac2756 != null && tac2756.length == EditFile.TACTICS_SIZE) {
				importTactics2756IntoCompact(tac2756, new Tactics(t));
			} else if (!t.isLibertadores() && tac132 != null && tac132.length == SpecialTeams.TACTICS_SIZE) {
				importTactics132IntoFull(tac132, new Tactics(t));
			}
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
		return slots.size() + " players imported into " + t.getName()
				+ (created > 0 ? " (" + created + " new player slot(s) created)" : " (replaced in-place)") + "." + notes.toString() + kitNote;
	}

	private static void importTactics2756IntoCompact(byte[] src, Tactics dst) {
		for (int k = 0; k < 7; k++) dst.setSetPiece(k, src[Tactics.SET_PIECES + k] & 0xFF);
		int b = Tactics.BLOCK;
		for (int i = 1; i <= 10; i++) dst.setPosition(i, src[b + Tactics.POS + 2 * (i - 1)] & 0xFF, src[b + Tactics.POS + 2 * (i - 1) + 1] & 0xFF);
		for (int i = 0; i <= 10; i++) {
			dst.setRole(i, src[b + Tactics.ROLE + i] & 0xFF);
			dst.setArrows(i, src[b + Tactics.ARROWS + i] & 0xFF);
			dst.setEmphasis(i, src[b + Tactics.EMPHASIS + i] & 0xFF);
		}
		for (int s = 0; s < 7; s++) dst.setSlider(s, src[b + Tactics.SLIDERS + s] & 0xFF);
	}

	private static void importTactics132IntoFull(byte[] src, Tactics dst) {
		for (int k = 0; k < 7; k++) dst.setSetPiece(k, src[Tactics.C_SET_PIECES + k] & 0xFF);
		for (int i = 1; i <= 10; i++) dst.setPosition(i, src[Tactics.C_DEPTH + (i - 1)] & 0xFF, src[Tactics.C_ACROSS + (i - 1)] & 0xFF);
		for (int i = 0; i <= 10; i++) {
			dst.setRole(i, src[Tactics.C_ROLE + i] & 0xFF);
			dst.setArrows(i, src[Tactics.C_ARROWS + i] & 0xFF);
			dst.setEmphasis(i, src[Tactics.C_EMPHASIS + i] & 0xFF);
		}
		for (int s = 0; s < 7; s++) dst.setSlider(s, src[Tactics.C_SLIDERS + s] & 0xFF);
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
