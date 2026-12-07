package editor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Kitserver 13 (juce, Robbie, jminhano; v13.4.0.0 supports PES 2013 demo, 1.03, 1.04). Install = copy the
 * "kitserver" folder into the game folder; the game only loads it once manager.exe has "attached" it to pes2013.exe,
 * which adds an import of "kitserver\kload" to the exe. See docs/08 of the knowledge repo.
 */
public class Kitserver {
	public final File game;

	public Kitserver(File game) {
		this.game = game;
	}

	public File folder() {
		return new File(game, "kitserver");
	}

	public boolean installed() {
		return new File(folder(), "kload.dll").isFile() && new File(folder(), "manager.exe").isFile();
	}

	public File exe() {
		return new File(game, "pes2013.exe");
	}

	/** The folder name the exe loads kload from ("kitserver", "Server"...), or null when nothing is attached. */
	public String attachedFolder() {
		File f = exe();
		if (!f.isFile()) return null;
		try {
			byte[] b = Files.readAllBytes(f.toPath());
			byte[] k = "\\kload".getBytes("US-ASCII");
			outer: for (int i = 1; i + k.length <= b.length; i++) {
				for (int j = 0; j < k.length; j++) if ((b[i + j] | (j > 1 ? 0x20 : 0)) != (k[j] | (j > 1 ? 0x20 : 0))) continue outer;
				int s = i;
				while (s > 0 && b[s - 1] >= 0x21 && b[s - 1] < 0x7F) s--;
				String c = new String(b, s, i - s, "US-ASCII");
				// the bytes before the path can look like letters: take the longest ending that is a folder of the game
				for (int q = 0; q < c.length(); q++) if (new File(game, c.substring(q)).isDirectory()) return c.substring(q);
				for (String n : new String[] { "kitserver", "Server" }) if (c.toLowerCase().endsWith(n.toLowerCase())) return n;
				return c;
			}
		} catch (IOException e) {
			return null;
		}
		return null;
	}

	/** Checks that a folder is an unpacked kitserver (the one with manager.exe, kload.dll and config.txt). */
	public static String checkSource(File src) {
		if (src == null || !src.isDirectory()) return "Not a folder.";
		for (String n : new String[] { "manager.exe", "kload.dll", "config.txt" })
			if (!new File(src, n).isFile()) return "This folder has no " + n + ": choose the unpacked \"kitserver\" folder.";
		return null;
	}

	/**
	 * Copies the kitserver folder into game\kitserver. New files are copied; program files (.dll, .exe) that already
	 * exist are replaced after a backup in kitserver\editor-backups\install-<time>; existing settings and content
	 * (config.txt, GDB, example-root, any other file) are kept. Returns the list of what was done.
	 */
	public List<String> install(File src) throws IOException {
		String err = checkSource(src);
		if (err != null) throw new IOException(err);
		if (src.getCanonicalFile().equals(folder().getCanonicalFile())) throw new IOException("That is already the game's kitserver folder.");
		List<String> log = new ArrayList<String>();
		File backup = new File(folder(), "editor-backups" + File.separator + "install-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
		copy(src, folder(), "", backup, log);
		return log;
	}

	/** True when the jar carries kitserver (resources/kitserver, listed in kitserver/files.txt). */
	public static boolean bundled() {
		return Kitserver.class.getResource("/kitserver/files.txt") != null;
	}

	/** Installs the kitserver that comes inside the editor (same rules as install(File)). */
	public List<String> installBundled() throws IOException {
		java.io.InputStream li = Kitserver.class.getResourceAsStream("/kitserver/files.txt");
		if (li == null) throw new IOException("This editor build has no kitserver inside.");
		List<String> log = new ArrayList<String>();
		File backup = new File(folder(), "editor-backups" + File.separator + "install-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
		java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(li, "UTF-8"));
		try {
			String rel;
			while ((rel = r.readLine()) != null) {
				rel = rel.trim();
				if (rel.isEmpty() || rel.equals("files.txt")) continue;
				java.io.InputStream in = Kitserver.class.getResourceAsStream("/kitserver/" + rel);
				if (in == null) continue;
				byte[] data;
				try {
					java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
					byte[] buf = new byte[65536];
					int n;
					while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
					data = bo.toByteArray();
				} finally {
					in.close();
				}
				File t = new File(folder(), rel.replace('/', File.separatorChar));
				String low = rel.toLowerCase();
				if (!t.exists()) {
					t.getParentFile().mkdirs();
					Files.write(t.toPath(), data);
					log.add("added " + rel);
				} else if ((low.endsWith(".dll") || low.endsWith(".exe")) && !java.util.Arrays.equals(data, Files.readAllBytes(t.toPath()))) {
					File b = new File(backup, rel.replace('/', File.separatorChar));
					b.getParentFile().mkdirs();
					Files.copy(t.toPath(), b.toPath(), StandardCopyOption.REPLACE_EXISTING);
					Files.write(t.toPath(), data);
					log.add("updated " + rel + " (old one in " + backup.getName() + ")");
				}
			}
		} finally {
			r.close();
		}
		new File(folder(), "example-root" + File.separator + "img").mkdirs();
		new File(folder(), "log").mkdirs();
		return log;
	}

	/** Starts the game (pes2013.exe) from its folder. Windows only. */
	public void startGame() throws IOException {
		if (!exe().isFile()) throw new IOException("No pes2013.exe in " + game);
		if (!System.getProperty("os.name", "").toLowerCase().contains("win")) throw new IOException("The game runs on Windows only.");
		new ProcessBuilder(exe().getPath()).directory(game).start();
	}

	private void copy(File from, File to, String rel, File backup, List<String> log) throws IOException {
		File[] fs = from.listFiles();
		if (fs == null) return;
		if (!to.isDirectory() && !to.mkdirs()) throw new IOException("Cannot create " + to);
		for (File f : fs) {
			String r = rel.isEmpty() ? f.getName() : rel + File.separator + f.getName();
			File t = new File(to, f.getName());
			if (f.isDirectory()) {
				if (f.getName().equals("editor-backups") || f.getName().equals("log")) continue;
				copy(f, t, r, backup, log);
			} else if (!t.exists()) {
				Files.copy(f.toPath(), t.toPath());
				log.add("added " + r);
			} else {
				String n = f.getName().toLowerCase();
				if ((n.endsWith(".dll") || n.endsWith(".exe")) && !same(f, t)) {
					File b = new File(backup, r);
					b.getParentFile().mkdirs();
					Files.copy(t.toPath(), b.toPath(), StandardCopyOption.REPLACE_EXISTING);
					Files.copy(f.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
					log.add("updated " + r + " (old one in " + backup.getName() + ")");
				}
			}
		}
	}

	private static boolean same(File a, File b) throws IOException {
		return a.length() == b.length() && java.util.Arrays.equals(Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath()));
	}

	/** Starts a kitserver program (manager.exe, config.exe) in its folder. Windows only. */
	public void run(String exe) throws IOException {
		File f = new File(folder(), exe);
		if (!f.isFile()) throw new IOException("No " + f.getPath() + ". Install kitserver first.");
		if (!System.getProperty("os.name", "").toLowerCase().contains("win")) throw new IOException("Kitserver programs run on Windows only.");
		new ProcessBuilder(f.getPath()).directory(folder()).start();
	}

	public File manual() {
		for (String d : new String[] { "doc", "docs" }) {
			File m = new File(new File(folder(), d), "manual.html");
			if (m.isFile()) return m;
		}
		return null;
	}
}
