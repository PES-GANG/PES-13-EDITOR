package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Kitserver's afs2fs: files in <root>\img\<dtXX.img>\<anything>_<entry>.bin replace .img entries without
 * touching the .img. Roots come from [afs2fs] img.dir in the kitserver config.txt (relative to its folder);
 * when several roots have the same entry, the last root wins. Patches like PesJP keep their kitserver in a
 * "Server" folder: when Server\config.txt exists, that one is used.
 */
public class Afs2fs {
	public final File game;
	public final List<File> roots = new ArrayList<File>();
	public final File kitserverFolder;
	private final boolean attached;

	public Afs2fs(File gameFolder) {
		game = gameFolder;
		File ks = new File(gameFolder, "Server");
		if (!new File(ks, "config.txt").isFile()) ks = new File(gameFolder, "kitserver");
		kitserverFolder = ks;
		File cfg = new File(ks, "config.txt");
		try {
			if (cfg.isFile()) {
				boolean in = false;
				for (String line : new String(Files.readAllBytes(cfg.toPath()), StandardCharsets.UTF_8).replace("﻿", "").split("\r?\n")) {
					String t = line.trim();
					if (t.startsWith("[")) in = t.equalsIgnoreCase("[afs2fs]");
					else if (in && t.startsWith("img.dir")) {
						int eq = t.indexOf('=');
						if (eq < 0) continue;
						String v = t.substring(eq + 1).trim().replace("\"", "");
						File r = new File(v);
						if (!r.isAbsolute()) r = new File(ks, v);
						roots.add(r);
					}
				}
			}
		} catch (IOException e) {
			// no roots
		}
		// Only treat afs2fs as active when kitserver is actually attached to pes2013.exe (when exe exists)
		if (roots.isEmpty()) attached = false;
		else if (new File(gameFolder, "pes2013.exe").isFile()) attached = new Kitserver(gameFolder).attachedFolder() != null;
		else attached = true;
	}

	public boolean available() {
		return !roots.isEmpty() && attached;
	}

	/**
	 * Where the editor writes new files: the first root of a patch's Server folder (its main content, e.g.
	 * "Files"), otherwise the last root (it wins over the others). Entries that already have a file are
	 * written into that same file (after a backup).
	 */
	public File writeRoot() {
		if (roots.isEmpty()) return null;
		return kitserverFolder.getName().equalsIgnoreCase("Server") ? roots.get(0) : roots.get(roots.size() - 1);
	}

	/**
	 * Entry number of an afs2fs file name, read like kitserver does: the digits right after the last "_"
	 * ("emblemas y logos_2739 - copia.bin" is entry 2739 too).
	 */
	public static int entryOf(String fileName) {
		int us = fileName.lastIndexOf('_');
		if (us < 0) return -1;
		int i = us + 1, v = 0, n = 0;
		while (i < fileName.length() && Character.isDigit(fileName.charAt(i)) && n < 9) {
			v = v * 10 + (fileName.charAt(i) - '0');
			i++;
			n++;
		}
		return n == 0 ? -1 : v;
	}

	/** The file that replaces an entry (the one the game uses), or null. */
	public File override(String img, int entry) {
		if (!attached) return null;
		File found = null;
		for (File r : roots) {
			File[] fs = new File(new File(r, "img"), img).listFiles();
			if (fs == null) continue;
			java.util.Arrays.sort(fs); // the last one in name order wins, as when kitserver lists the folder
			for (File f : fs) {
				if (f.isFile() && !f.getName().contains(".bak-") && entryOf(f.getName()) == entry) found = f;
			}
		}
		return found;
	}

	/** Writes the replacement: into the file the game uses now for that entry, or a new "<prefix>_<entry>.bin". */
	public File write(String img, int entry, String prefix, byte[] data) throws IOException {
		return write(img, entry, prefix, ".bin", data);
	}

	/** Writes the replacement with a chosen extension (e.g. ".adx" for dt00_*.img commentary clips). */
	public File write(String img, int entry, String prefix, String ext, byte[] data) throws IOException {
		File root = writeRoot();
		if (root == null) throw new IOException("afs2fs has no img.dir in " + kitserverFolder.getName() + "\\config.txt.");
		File target = override(img, entry);
		if (target == null) {
			File dir = new File(new File(root, "img"), img);
			dir.mkdirs();
			target = new File(dir, prefix.replaceAll("[^A-Za-z0-9-]", "") + "_" + entry + ext);
		}
		if (target.exists()) backup(target, img);
		Files.write(target.toPath(), data);
		return target;
	}

	/**
	 * Backups never go inside the afs2fs img folders (afs2fs would read "x_2739.bin.bak" as entry 2739 too):
	 * they go to <kitserver>\editor-backups\<dtXX.img>\<file>.<date>.bak, once per file and session.
	 */
	private static final java.util.Set<String> backedUp = new java.util.HashSet<String>();

	File backupDir(String img) {
		return new File(new File(kitserverFolder, "editor-backups"), img);
	}

	void backup(File f, String img) throws IOException {
		if (!f.isFile() || backedUp.contains(f.getAbsolutePath())) return;
		File d = backupDir(img);
		d.mkdirs();
		String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
		Files.copy(f.toPath(), new File(d, f.getName() + "." + stamp + ".bak").toPath());
		backedUp.add(f.getAbsolutePath());
	}

	/**
	 * Undoes the editor's changes to an entry: when there is a backup of the file (the editor overwrote a
	 * patch's file), the oldest backup is put back; otherwise the editor's file is taken away (backed up first).
	 */
	public File remove(String img, int entry) throws IOException {
		File f = override(img, entry);
		if (f == null) return null;
		File oldest = null;
		File[] baks = backupDir(img).listFiles();
		if (baks != null) {
			for (File b : baks) {
				if (b.getName().startsWith(f.getName() + ".") && b.getName().endsWith(".bak")
						&& (oldest == null || b.getName().compareTo(oldest.getName()) < 0)) oldest = b;
			}
		}
		backup(f, img);
		if (oldest != null) {
			Files.copy(oldest.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			return f;
		}
		if (!f.delete()) throw new IOException("Could not delete " + f.getPath());
		return f;
	}

}
