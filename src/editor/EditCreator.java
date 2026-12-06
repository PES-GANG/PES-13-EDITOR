package editor;

import java.awt.Component;
import java.io.File;
import java.io.IOException;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;

/**
 * Creates the EDIT.bin in the game's save folder (Documents\KONAMI\Pro Evolution Soccer 2013\save) when there is none.
 * <p>
 * The game builds EDIT.bin itself from its internal database the first time edit data is saved; the editor cannot
 * build that database from nothing. So there are two ways:
 * <ol>
 * <li><b>From a copy</b>: any PES 2013 PC EDIT.bin (another PC, a USB stick, a patch, encrypted or decrypted).
 * PES 2013 PC saves are not tied to the PC (fixed encryption, see docs/01), so the copy is validated and written,
 * encrypted, to the save folder (a .bak is made if a file is already there).</li>
 * <li><b>By the game</b>: the game is started (when the game folder is known) and the steps to make it save
 * edit data are shown; the dialog then waits for the file to appear.</li>
 * </ol>
 */
public final class EditCreator {
	private EditCreator() {
	}

	public static File saveFolder() {
		return new File(System.getProperty("user.home"), "Documents" + File.separator + "KONAMI" + File.separator
				+ "Pro Evolution Soccer 2013" + File.separator + "save");
	}

	public static File defaultEdit() {
		return new File(saveFolder(), "EDIT.bin");
	}

	/** Shows the create dialog; returns the new EDIT.bin, or null when nothing was created. */
	public static File run(Component parent, File gameFolder) {
		File target = defaultEdit();
		String msg = "<html><b>Create EDIT.bin</b><br><br>"
				+ "The editor needs the EDIT.bin the game keeps in<br><tt>" + saveFolder().getPath() + "</tt><br>"
				+ (target.isFile() ? "<br><b>There is already an EDIT.bin there</b> (a backup will be made).<br>"
						: "<br>There is no EDIT.bin there yet.<br>")
				+ "<br><b>From a copy</b>: use an EDIT.bin from another PC, a USB stick or a patch<br>"
				+ "(PES 2013 saves are not tied to the PC). It is checked and copied, encrypted, to the save folder.<br><br>"
				+ "<b>Let the game create it</b>: the game makes it the first time it saves edit data.</html>";
		Object[] opts = { "From a copy...", "Let the game create it...", "Cancel" };
		int r = JOptionPane.showOptionDialog(parent, msg, "Create EDIT.bin", JOptionPane.DEFAULT_OPTION,
				JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
		if (r == 0) return fromCopy(parent, target);
		if (r == 1) return byGame(parent, gameFolder, target);
		return null;
	}

	/** Validates src as an EDIT.bin and writes it, encrypted, to target. */
	public static File install(File src, File target) throws IOException {
		EditFile e = EditFile.load(src); // throws with a clear message when it is not an EDIT.bin
		File dir = target.getParentFile();
		if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
			throw new IOException("Could not create the folder " + dir.getPath());
		}
		if (src.getCanonicalFile().equals(target.getCanonicalFile())) return target;
		e.save(target, true);
		return target;
	}

	private static File fromCopy(Component parent, File target) {
		JFileChooser fc = new JFileChooser();
		fc.setDialogTitle("Select an EDIT.bin to copy (another PC, USB, patch...)");
		if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return null;
		try {
			File out = install(fc.getSelectedFile(), target);
			JOptionPane.showMessageDialog(parent, "EDIT.bin created:\n" + out.getPath(), "Create EDIT.bin",
					JOptionPane.INFORMATION_MESSAGE);
			return out;
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(parent, "Could not create EDIT.bin:\n" + ex.getMessage(), "Create EDIT.bin",
					JOptionPane.ERROR_MESSAGE);
			return null;
		}
	}

	private static File byGame(Component parent, File gameFolder, File target) {
		File exe = gameFolder == null ? null : new File(gameFolder, "pes2013.exe");
		boolean started = false;
		if (exe != null && exe.isFile()) {
			try {
				new ProcessBuilder(exe.getPath()).directory(gameFolder).start();
				started = true;
			} catch (IOException ex) {
				// shown below as "start the game yourself"
			}
		}
		long before = target.isFile() ? target.lastModified() : 0;
		String steps = "<html>" + (started ? "The game is starting.<br><br>" : "Start PES 2013.<br><br>")
				+ "1. In the main menu go to <b>Extras &gt; Edit</b> (Editar).<br>"
				+ "2. Change anything small (e.g. a shirt number) and change it back.<br>"
				+ "3. Leave Edit mode and answer <b>Yes</b> when the game asks to save the edit data.<br>"
				+ "4. Close the game and press <b>Check</b> here.<br><br>"
				+ "The file appears as <tt>" + target.getPath() + "</tt></html>";
		Object[] opts = { "Check", "Cancel" };
		while (true) {
			int r = JOptionPane.showOptionDialog(parent, steps, "Create EDIT.bin with the game",
					JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
			if (r != 0) return null;
			if (target.isFile() && target.lastModified() != before) {
				try {
					EditFile.load(target);
					return target;
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(parent, "The game wrote " + target.getName()
							+ " but it could not be read:\n" + ex.getMessage(), "Create EDIT.bin",
							JOptionPane.ERROR_MESSAGE);
					return null;
				}
			}
			JOptionPane.showMessageDialog(parent, "There is no new EDIT.bin yet in\n" + saveFolder().getPath(),
					"Create EDIT.bin", JOptionPane.WARNING_MESSAGE);
		}
	}
}
