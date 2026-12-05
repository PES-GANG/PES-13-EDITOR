package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kitserver 13 GDB (kitserver\GDB): faces\map.txt (player id -> face.bin, hair.bin) and uni\map.txt
 * (team id -> kit folder). Lines that are not entries (comments, blank lines) are kept as they are.
 * Every file is backed up (.bak-date) the first time the editor writes it in a session.
 */
public class Gdb {
	public final File root;
	private static final Set<String> backedUp = new HashSet<String>();

	public Gdb(File root) {
		this.root = root;
	}

	/** kitserver\GDB from a game folder, a kitserver folder or the GDB folder itself. */
	public static File find(File dir) {
		if (dir == null) return null;
		File[] c = { new File(dir, "kitserver" + File.separator + "GDB"), new File(dir, "GDB"), dir };
		for (File f : c) {
			if (new File(f, "faces").isDirectory() || new File(f, "uni").isDirectory()) return f;
		}
		return null;
	}

	public File faces() {
		return new File(root, "faces");
	}

	public File uni() {
		return new File(root, "uni");
	}

	// ---- map.txt ----
	/** One line of a map.txt: id plus quoted values, or a raw line. */
	public static class Line {
		public int id = -1;
		public String raw;
		public String[] values = new String[0];

		String text() {
			if (id < 0) return raw;
			StringBuilder sb = new StringBuilder().append(id);
			for (String v : values) sb.append(", ").append(v == null || v.isEmpty() ? "" : "\"" + v + "\"");
			String s = sb.toString();
			while (s.endsWith(", ")) s = s.substring(0, s.length() - 2);
			return s;
		}
	}

	public static List<Line> readMap(File f) throws IOException {
		List<Line> out = new ArrayList<Line>();
		if (!f.isFile()) return out;
		String all = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).replace("﻿", "");
		for (String s : all.split("\r?\n", -1)) {
			Line l = new Line();
			l.raw = s;
			String t = s.trim();
			if (!t.isEmpty() && !t.startsWith("#") && !t.startsWith(";")) {
				String[] parts = t.split(",", -1);
				try {
					String idText = parts[0].trim();
					l.id = idText.toLowerCase().startsWith("0x") ? Integer.parseInt(idText.substring(2), 16) : Integer.parseInt(idText);
					l.values = new String[parts.length - 1];
					for (int i = 1; i < parts.length; i++) l.values[i - 1] = unquote(parts[i]);
				} catch (NumberFormatException e) {
					l.id = -1;
				}
			}
			out.add(l);
		}
		while (!out.isEmpty() && out.get(out.size() - 1).id < 0 && out.get(out.size() - 1).raw.trim().isEmpty()) out.remove(out.size() - 1);
		return out;
	}

	private static String unquote(String s) {
		s = s.trim().replace('“', '"').replace('”', '"');
		if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
		return s.trim();
	}

	public static void writeMap(File f, List<Line> lines) throws IOException {
		backup(f);
		StringBuilder sb = new StringBuilder();
		for (Line l : lines) sb.append(l.text()).append("\r\n");
		f.getParentFile().mkdirs();
		Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
	}

	public static void backup(File f) throws IOException {
		if (!f.isFile() || backedUp.contains(f.getAbsolutePath())) return;
		String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
		Files.copy(f.toPath(), new File(f.getPath() + ".bak-" + stamp).toPath());
		backedUp.add(f.getAbsolutePath());
	}

	public static Line find(List<Line> lines, int id) {
		for (Line l : lines) {
			if (l.id == id) return l;
		}
		return null;
	}

	// ---- faces ----
	/** {face, hair} relative to GDB\faces ("" when not set), or null when the player has no entry. */
	public String[] face(int playerId) throws IOException {
		Line l = find(readMap(new File(faces(), "map.txt")), playerId);
		if (l == null) return null;
		return new String[] { l.values.length > 0 ? l.values[0] : "", l.values.length > 1 ? l.values[1] : "" };
	}

	/** Sets (or removes, when both are empty) the face/hair of a player in faces\map.txt. */
	public void setFace(int playerId, String face, String hair) throws IOException {
		File m = new File(faces(), "map.txt");
		List<Line> lines = readMap(m);
		Line l = find(lines, playerId);
		boolean empty = (face == null || face.isEmpty()) && (hair == null || hair.isEmpty());
		if (empty) {
			if (l != null) lines.remove(l);
		} else {
			if (l == null) {
				l = new Line();
				l.id = playerId;
				lines.add(l);
			}
			l.values = new String[] { face == null ? "" : face, hair == null ? "" : hair };
		}
		writeMap(m, lines);
	}

	/**
	 * Path of a file relative to GDB\faces; a file from outside the GDB is copied first into
	 * GDB\faces\Imported (an existing file with the same name and size is reused).
	 */
	public String importFace(File f) throws IOException {
		String rel = relative(faces(), f);
		if (rel != null) return rel;
		File dir = new File(faces(), "Imported");
		dir.mkdirs();
		File dest = new File(dir, f.getName());
		int n = 2;
		while (dest.exists() && dest.length() != f.length()) {
			String nm = f.getName();
			int dot = nm.lastIndexOf('.');
			dest = new File(dir, (dot > 0 ? nm.substring(0, dot) : nm) + "_" + n++ + (dot > 0 ? nm.substring(dot) : ""));
		}
		if (!dest.exists()) Files.copy(f.toPath(), dest.toPath());
		return relative(faces(), dest);
	}

	public static String relative(File base, File f) throws IOException {
		String b = base.getCanonicalPath() + File.separator, p = f.getCanonicalPath();
		if (!p.toLowerCase().startsWith(b.toLowerCase())) return null;
		return p.substring(b.length()).replace('/', '\\');
	}

	public File faceFile(String rel) {
		return rel == null || rel.isEmpty() ? null : new File(faces(), rel.replace('\\', File.separatorChar));
	}

	// ---- kits ----
	public String kitFolder(int teamId) throws IOException {
		Line l = find(readMap(new File(uni(), "map.txt")), teamId);
		return l == null || l.values.length == 0 ? null : l.values[0];
	}

	public void setKitFolder(int teamId, String folder) throws IOException {
		File m = new File(uni(), "map.txt");
		List<Line> lines = readMap(m);
		Line l = find(lines, teamId);
		if (folder == null || folder.isEmpty()) {
			if (l != null) lines.remove(l);
		} else {
			if (l == null) {
				l = new Line();
				l.id = teamId;
				lines.add(l);
			}
			l.values = new String[] { folder };
		}
		writeMap(m, lines);
	}

	public File kitDir(int teamId) throws IOException {
		String f = kitFolder(teamId);
		return f == null ? null : new File(uni(), f.replace('\\', File.separatorChar));
	}

	/** Copies a folder (recursively), replacing files with the same name. */
	public static void copyDir(File from, File to) throws IOException {
		to.mkdirs();
		File[] fs = from.listFiles();
		if (fs == null) return;
		for (File f : fs) {
			File d = new File(to, f.getName());
			if (f.isDirectory()) copyDir(f, d);
			else {
				if (d.exists()) backup(d);
				Files.copy(f.toPath(), d.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}
}
