package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/**
 * Tools > PES 2013 Updater: installs Patch 1.04 into the editor's configured game folder
 * and Data Pack 6.0 (dt0f.img) into C:\ProgramData\KONAMI\Pro Evolution Soccer 2013\download,
 * in that order, with automatic backups and Restore.
 */
public class UpdaterDialog {
	private static final String KEY_PATCH = "updaterPatch104Folder";
	private static final String KEY_DLC = "updaterDlc60Folder";

	public static File dlcDownloadDir() {
		String pd = System.getenv("ProgramData");
		if (pd == null || pd.trim().isEmpty()) pd = "C:\\ProgramData";
		return new File(pd, "KONAMI" + File.separator + "Pro Evolution Soccer 2013" + File.separator + "download");
	}

	private static String defaultPath(Editor ed, String key, String downloadsSubfolder) {
		String saved = ed.setting(key);
		if (saved != null && !saved.trim().isEmpty() && new File(saved).exists()) return saved;
		File dl = new File(new File(System.getProperty("user.home"), "Downloads"), downloadsSubfolder);
		return dl.exists() ? dl.getPath() : "";
	}

	public static void show(final Editor ed) {
		final File game = ed.gameFolder(true);
		if (game == null) return;
		final File dlcDir = dlcDownloadDir();

		final JDialog d = new JDialog(ed, "PES 2013 Updater (Patch 1.04 + DLC 6.0)", true);

		final JTextField patchField = new JTextField(defaultPath(ed, KEY_PATCH, "rld-pes13104"), 38);
		final JTextField dlcField = new JTextField(defaultPath(ed, KEY_DLC, "PES2013_pc_dlc6.0"), 38);
		final JLabel statusLbl = new JLabel(" ");
		final JLabel progressLbl = new JLabel("Ready.");
		final JProgressBar bar = new JProgressBar(0, 100);
		bar.setStringPainted(true);

		final Runnable refreshStatus = new Runnable() {
			public void run() {
				File exe = new File(game, "pes2013.exe");
				File dt0f = new File(dlcDir, "dt0f.img");
				Kitserver ks = new Kitserver(game);
				String exeTxt = exe.isFile() ? String.format("%.2f MB", exe.length() / 1048576.0) : "missing";
				String dlcTxt = dt0f.isFile() ? String.format("installed (%.2f MB)", dt0f.length() / 1048576.0) : "not installed";
				String ksTxt = ks.attachedFolder() != null ? "Kitserver attached" : (ks.installed() ? "Kitserver installed (not attached)" : "no Kitserver");
				statusLbl.setText("<html><b>Game folder:</b> " + game.getPath() + " (pes2013.exe: " + exeTxt + ", " + ksTxt + ")<br>"
						+ "<b>DLC folder:</b> " + dlcDir.getPath() + " (dt0f.img: " + dlcTxt + ")</html>");
			}
		};
		refreshStatus.run();

		JButton browsePatch = new JButton("Browse...");
		browsePatch.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File cur = new File(patchField.getText().trim());
				JFileChooser fc = new JFileChooser(cur.exists() ? cur : new File(System.getProperty("user.home"), "Downloads"));
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				fc.setDialogTitle("Select extracted Patch 1.04 folder (with pes2013.exe)");
				if (fc.showOpenDialog(d) == JFileChooser.APPROVE_OPTION) {
					patchField.setText(fc.getSelectedFile().getPath());
					ed.setSetting(KEY_PATCH, fc.getSelectedFile().getPath());
				}
			}
		});

		JButton browseDlc = new JButton("Browse...");
		browseDlc.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File cur = new File(dlcField.getText().trim());
				JFileChooser fc = new JFileChooser(cur.exists() ? cur : new File(System.getProperty("user.home"), "Downloads"));
				fc.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
				fc.setDialogTitle("Select extracted Data Pack 6.0 folder (or dt0f.img)");
				if (fc.showOpenDialog(d) == JFileChooser.APPROVE_OPTION) {
					dlcField.setText(fc.getSelectedFile().getPath());
					ed.setSetting(KEY_DLC, fc.getSelectedFile().getPath());
				}
			}
		});

		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;

		JLabel note = new JLabel("<html><body style='width:600px'><b>PES 2013 Updater.</b> Installs <b>Patch 1.04</b> first into the "
				+ "game folder already selected in the editor (<tt>" + game.getPath() + "</tt>), and then copies <b>Data Pack 6.0</b> "
				+ "(<tt>dt0f.img</tt>) into <tt>" + dlcDir.getPath() + "</tt> (where PES 2013 reads DLCs). "
				+ "Existing files are backed up automatically before overwriting.</body></html>");
		c.gridx = 0; c.gridy = 0; c.gridwidth = 3; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
		form.add(note, c);

		c.gridy = 1;
		form.add(statusLbl, c);

		c.gridwidth = 1; c.weightx = 0; c.fill = GridBagConstraints.NONE;
		c.gridx = 0; c.gridy = 2; form.add(new JLabel("1. Patch 1.04 folder:"), c);
		c.gridx = 1; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; form.add(patchField, c);
		c.gridx = 2; c.weightx = 0; c.fill = GridBagConstraints.NONE; form.add(browsePatch, c);

		c.gridx = 0; c.gridy = 3; form.add(new JLabel("2. Data Pack 6.0 folder / dt0f.img:"), c);
		c.gridx = 1; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; form.add(dlcField, c);
		c.gridx = 2; c.weightx = 0; c.fill = GridBagConstraints.NONE; form.add(browseDlc, c);

		c.gridx = 0; c.gridy = 4; c.gridwidth = 3; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
		form.add(bar, c);
		c.gridy = 5;
		form.add(progressLbl, c);

		final JButton installBoth = new JButton("Install 1.04 + DLC 6.0");
		final JButton install104 = new JButton("Install 1.04 only");
		final JButton installDlc = new JButton("Install DLC 6.0 only");
		final JButton restoreBtn = new JButton("Restore backup");
		final JButton ksBtn = new JButton("Kitserver...");
		final JButton closeBtn = new JButton("Close");
		final JButton[] actionBtns = { installBoth, install104, installDlc, restoreBtn, ksBtn, closeBtn };

		final ActionListener runInstall = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				final boolean do104 = e.getSource() == installBoth || e.getSource() == install104;
				final boolean doDlc = e.getSource() == installBoth || e.getSource() == installDlc;
				final File patchSrc = new File(patchField.getText().trim());
				final File dlcSrc = new File(dlcField.getText().trim());

				if (do104 && (!patchSrc.isDirectory() || !new File(patchSrc, "pes2013.exe").isFile())) {
					JOptionPane.showMessageDialog(d, "Select a valid Patch 1.04 folder containing pes2013.exe.", "Patch 1.04",
							JOptionPane.WARNING_MESSAGE);
					return;
				}
				if (doDlc && findDlcFiles(dlcSrc).isEmpty()) {
					JOptionPane.showMessageDialog(d, "Select a valid Data Pack 6.0 folder or dt0f.img file.", "Data Pack 6.0",
							JOptionPane.WARNING_MESSAGE);
					return;
				}
				if (do104) ed.setSetting(KEY_PATCH, patchSrc.getPath());
				if (doDlc) ed.setSetting(KEY_DLC, dlcSrc.getPath());

				for (JButton b : actionBtns) b.setEnabled(false);
				bar.setIndeterminate(true);
				progressLbl.setText("Installing...");

				new SwingWorker<String, String>() {
					protected String doInBackground() throws Exception {
						StringBuilder rep = new StringBuilder();
						if (do104) {
							publish("Step 1/2: Backing up and installing Patch 1.04 into " + game.getPath() + "...");
							List<String> copied = installPatch104(patchSrc, game);
							rep.append("Patch 1.04 installed into ").append(game.getPath()).append(": ").append(copied).append('\n');
						}
						if (doDlc) {
							publish("Step 2/2: Copying Data Pack 6.0 (dt0f.img) into " + dlcDir.getPath() + "...");
							List<String> copied = installDlc60(dlcSrc, dlcDir);
							rep.append("Data Pack 6.0 installed into ").append(dlcDir.getPath()).append(": ").append(copied).append('\n');
						}
						return rep.toString();
					}

					protected void process(List<String> chunks) {
						if (!chunks.isEmpty()) progressLbl.setText(chunks.get(chunks.size() - 1));
					}

					protected void done() {
						bar.setIndeterminate(false);
						bar.setValue(100);
						for (JButton b : actionBtns) b.setEnabled(true);
						refreshStatus.run();
						try {
							String rep = get();
							progressLbl.setText("Done.");
							boolean remindKs = do104 && new Kitserver(game).installed();
							String extra = remindKs
									? "\nNote: replacing pes2013.exe detaches Kitserver. Click 'Kitserver...' and press [Attach] again."
									: "";
							JOptionPane.showMessageDialog(d, rep + extra, "PES 2013 Updater", JOptionPane.INFORMATION_MESSAGE);
						} catch (Exception ex) {
							bar.setValue(0);
							progressLbl.setText("Failed.");
							Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
							JOptionPane.showMessageDialog(d, "Update failed:\n" + cause.getMessage(), "PES 2013 Updater",
									JOptionPane.ERROR_MESSAGE);
						}
					}
				}.execute();
			}
		};

		installBoth.addActionListener(runInstall);
		install104.addActionListener(runInstall);
		installDlc.addActionListener(runInstall);
		restoreBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					String rep = restoreLatest(game, dlcDir);
					refreshStatus.run();
					JOptionPane.showMessageDialog(d, rep, "Restore backup", JOptionPane.INFORMATION_MESSAGE);
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(d, ex.getMessage(), "Restore backup", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		ksBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				KitserverDialog.show(ed);
				refreshStatus.run();
			}
		});
		closeBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.dispose();
			}
		});

		JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		btns.add(installBoth);
		btns.add(install104);
		btns.add(installDlc);
		btns.add(restoreBtn);
		btns.add(ksBtn);
		btns.add(closeBtn);

		JPanel root = new JPanel(new BorderLayout(8, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		root.add(form, BorderLayout.CENTER);
		root.add(btns, BorderLayout.SOUTH);

		d.setContentPane(root);
		d.pack();
		d.setLocationRelativeTo(ed);
		d.setVisible(true);
	}

	/** Copies Patch 1.04 binaries (.exe, .dll) into gameFolder with a timestamped backup of overwritten files. */
	public static List<String> installPatch104(File patchDir, File gameFolder) throws IOException {
		if (!patchDir.isDirectory()) throw new IOException("Patch folder not found: " + patchDir.getPath());
		File[] files = patchDir.listFiles();
		if (files == null) throw new IOException("Cannot read patch folder: " + patchDir.getPath());
		List<File> toCopy = new ArrayList<File>();
		for (File f : files) {
			if (!f.isFile()) continue;
			String n = f.getName().toLowerCase();
			if (n.endsWith(".exe") || n.endsWith(".dll")) toCopy.add(f);
		}
		if (toCopy.isEmpty()) throw new IOException("No .exe or .dll files found in " + patchDir.getPath());

		String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
		File bakDir = new File(new File(gameFolder, "editor-backups"), "updater-104-" + stamp);
		List<String> copied = new ArrayList<String>();
		for (File src : toCopy) {
			File dst = new File(gameFolder, src.getName());
			if (dst.isFile()) {
				bakDir.mkdirs();
				Files.copy(dst.toPath(), new File(bakDir, dst.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
			copied.add(src.getName());
		}
		return copied;
	}

	public static List<File> findDlcFiles(File dlcSrc) {
		List<File> out = new ArrayList<File>();
		if (dlcSrc == null || !dlcSrc.exists()) return out;
		if (dlcSrc.isFile()) {
			if (dlcSrc.getName().toLowerCase().endsWith(".img")) out.add(dlcSrc);
			return out;
		}
		File[] files = dlcSrc.listFiles();
		if (files == null) return out;
		for (File f : files) {
			if (f.isFile() && f.getName().toLowerCase().endsWith(".img")) out.add(f);
		}
		return out;
	}

	/** Copies Data Pack 6.0 .img files (dt0f.img) into ProgramData\KONAMI\Pro Evolution Soccer 2013\download with backup. */
	public static List<String> installDlc60(File dlcSrc, File dlcDir) throws IOException {
		List<File> imgs = findDlcFiles(dlcSrc);
		if (imgs.isEmpty()) throw new IOException("No .img files found in " + dlcSrc.getPath());
		if (!dlcDir.isDirectory() && !dlcDir.mkdirs()) {
			throw new IOException("Could not create DLC folder (try running as Administrator):\n" + dlcDir.getPath());
		}
		String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
		List<String> copied = new ArrayList<String>();
		for (File src : imgs) {
			File dst = new File(dlcDir, src.getName());
			if (dst.isFile()) {
				File bak = new File(dlcDir, src.getName() + ".bak-" + stamp);
				Files.copy(dst.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
			copied.add(src.getName());
		}
		return copied;
	}

	/** Restores the most recent Patch 1.04 backup from editor-backups/updater-104-* and/or latest dt0f.img.bak-*. */
	public static String restoreLatest(File gameFolder, File dlcDir) throws IOException {
		StringBuilder sb = new StringBuilder();
		File baksRoot = new File(gameFolder, "editor-backups");
		File latest104 = null;
		File[] dirs = baksRoot.listFiles();
		if (dirs != null) {
			for (File d : dirs) {
				if (d.isDirectory() && d.getName().startsWith("updater-104-")
						&& (latest104 == null || d.getName().compareTo(latest104.getName()) > 0)) {
					latest104 = d;
				}
			}
		}
		if (latest104 != null) {
			File[] fs = latest104.listFiles();
			if (fs != null) {
				for (File f : fs) {
					if (f.isFile()) Files.copy(f.toPath(), new File(gameFolder, f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
				sb.append("Restored Patch 1.04 backup from ").append(latest104.getName()).append(".\n");
			}
		}
		File latestDlc = null;
		File[] dlcFs = dlcDir.listFiles();
		if (dlcFs != null) {
			for (File f : dlcFs) {
				if (f.isFile() && f.getName().startsWith("dt0f.img.bak-")
						&& (latestDlc == null || f.getName().compareTo(latestDlc.getName()) > 0)) {
					latestDlc = f;
				}
			}
		}
		if (latestDlc != null) {
			Files.copy(latestDlc.toPath(), new File(dlcDir, "dt0f.img").toPath(), StandardCopyOption.REPLACE_EXISTING);
			sb.append("Restored DLC backup from ").append(latestDlc.getName()).append(".\n");
		}
		if (sb.length() == 0) return "No updater backups found to restore.";
		return sb.toString();
	}
}
