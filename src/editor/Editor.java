package editor;

import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Properties;

import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

/** PES Editor 2013 AIo: main window. */
public class Editor extends JFrame {
	public static final String VERSION = readVersion();
	private static final File CONFIG = new File(System.getProperty("user.home"), ".pes2013editor.properties");

	private EditFile file;
	private final TeamPanel teamPanel = new TeamPanel(this);
	private final TransferPanel transferPanel = new TransferPanel(this);
	private final CupPanel cupPanel = new CupPanel(this);
	private final JTabbedPane tabs = new JTabbedPane();
	private final JLabel status = new JLabel(" Open your PES 2013 files (File > Open).");
	private final Properties config = new Properties();

	public Editor() {
		super("PES Editor 2013 AIo " + VERSION);
		loadConfig();
		setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			public void windowClosing(WindowEvent e) {
				if (confirmLoseChanges()) System.exit(0);
			}
		});
		setJMenuBar(menus());
		tabs.addTab("Teams", teamPanel);
		tabs.addTab("Transfers", transferPanel);
		tabs.addTab("Cups", cupPanel);
		tabs.setEnabled(false);
		transferPanel.setOnChange(new Runnable() {
			public void run() {
				teamPanel.refresh();
				updateTitle();
			}
		});
		tabs.addChangeListener(new javax.swing.event.ChangeListener() {
			public void stateChanged(javax.swing.event.ChangeEvent e) {
				if (file == null) return;
				if (tabs.getSelectedComponent() == transferPanel) transferPanel.refresh();
				else if (tabs.getSelectedComponent() == cupPanel) cupPanel.refresh();
				else teamPanel.refresh();
				updateTitle();
			}
		});
		getContentPane().add(tabs, BorderLayout.CENTER);
		getContentPane().add(status, BorderLayout.SOUTH);
		setSize(1320, 760);
		setLocationRelativeTo(null);
	}

	private static String readVersion() {
		try {
			InputStream in = Editor.class.getResourceAsStream("/editor/version.txt");
			if (in == null) return "dev";
			byte[] b = new byte[64];
			int n = in.read(b);
			in.close();
			return new String(b, 0, Math.max(n, 0), "UTF-8").trim();
		} catch (IOException e) {
			return "dev";
		}
	}

	private JMenuBar menus() {
		JMenuBar bar = new JMenuBar();
		javax.swing.ToolTipManager.sharedInstance().setDismissDelay(60000);
		JMenu fm = new JMenu("File");
		fm.add(item("Open...", KeyEvent.VK_O, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				openDialog();
			}
		}));
		fm.add(item("Create EDIT.bin...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!confirmLoseChanges()) return;
				File f = EditCreator.run(Editor.this, gameFolderOrNull());
				if (f != null) open(f);
			}
		}));
		fm.add(item("Save", KeyEvent.VK_S, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				save(file == null ? null : file.file);
			}
		}));
		fm.add(item("Save as...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveAs();
			}
		}));
		fm.addSeparator();
		fm.add(item("Exit", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (confirmLoseChanges()) System.exit(0);
			}
		}));
		JMenu tm = new JMenu("Tools");
		JMenuItem leaguesItem = item("Edit league groups (leagues.txt)...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				editLeagues();
			}
		});
		leaguesItem.setToolTipText("<html><body style='width:380px'><b>What it does:</b> changes how teams are grouped and ordered "
				+ "in the editor's Teams list. It does not change the game.<br><br>"
				+ "<b>How:</b><br>1. Click here: leagues.txt opens in your text editor.<br>"
				+ "2. Each [Group name] is followed by team IDs, one per line. Rename groups or move lines between them.<br>"
				+ "3. Save the text file.<br>4. Click <i>Reload league groups</i> (just below).<br><br>"
				+ "To go back to the original groups, delete that leagues.txt and reload.</body></html>");
		tm.add(leaguesItem);
		JMenuItem reloadItem = item("Reload league groups", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				teamPanel.reloadLeagues();
				status.setText(" League groups from " + teamPanel.leaguesSource());
			}
		});
		reloadItem.setToolTipText("<html><body style='width:380px'><b>What it does:</b> reads the league groups again and redraws "
				+ "the Teams list.<br><br><b>What for:</b> to see your changes to leagues.txt without closing the editor.<br><br>"
				+ "<b>Why:</b> the groups are read only when the files are opened, so saving the text file alone changes nothing "
				+ "on screen.</body></html>");
		tm.add(reloadItem);
		tm.addSeparator();
		tm.add(item("Team selection: add / remove teams...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (file == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an EDIT.bin first.");
					return;
				}
				File game = gameFolder(true);
				if (game == null) return;
				SelectionDialog.show(Editor.this, game, file);
				teamPanel.reloadLeagues();
			}
		}));
		tm.add(item("Create new team...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (file == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an EDIT.bin first.");
					return;
				}
				File game = gameFolder(true);
				if (game == null || !NewTeamDialog.show(Editor.this, game, file)) return;
				teamPanel.setFile(file);
				transferPanel.setFile(file);
				cupPanel.setFile(file);
				teamPanel.reloadLeagues();
				updateTitle();
			}
		}));
		tm.add(item("Kitserver (install, attach, configure)...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				KitserverDialog.show(Editor.this);
			}
		}));
		tm.add(item("PES 2013 Updater (Patch 1.04 + DLC 6.0)...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				UpdaterDialog.show(Editor.this);
			}
		}));
		JMenuItem netSkipItem = item("Skip network check (pes2013.exe)...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				NetSkipPatcher.show(Editor.this);
			}
		});
		netSkipItem.setToolTipText("Zeros Konami's offline winning-eleven.net domains in pes2013.exe so the game skips the startup network timeout (backup created first).");
		tm.add(netSkipItem);
		tm.addSeparator();
		JMenuItem decItem = item("Decrypt a save file...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				cryptFile(true);
			}
		});
		decItem.setToolTipText("Decrypts a PES 2013 save file (EDIT.bin, OPTION.bin, ML, BAL...) into a readable .dec file for inspection or external tools.");
		tm.add(decItem);
		JMenuItem encItem = item("Encrypt a save file...", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				cryptFile(false);
			}
		});
		encItem.setToolTipText("Re-encrypts a decrypted .dec save file with valid PES 2013 checksums so the game can load it again.");
		tm.add(encItem);
		JMenu hm = new JMenu("Help");
		hm.add(item("About", 0, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				JOptionPane.showMessageDialog(Editor.this, "PES Editor 2013 AIo " + VERSION
						+ "\nEditor for PES 2013 (PC) EDIT.bin, based on PES Editor AIo for PES 6.\n"
						+ "javierchileno33 with Claude (Anthropic). GPL v3.\n\n"
						+ "Knowledge base: github.com/javierchileno33/pes-2013-conocimietnos", "About",
						JOptionPane.INFORMATION_MESSAGE);
			}
		}));
		bar.add(fm);
		bar.add(tm);
		bar.add(hm);
		return bar;
	}

	private JMenuItem item(String text, int key, ActionListener a) {
		JMenuItem i = new JMenuItem(text);
		if (key != 0) i.setAccelerator(KeyStroke.getKeyStroke(key, java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()));
		i.addActionListener(a);
		return i;
	}

	private File gameFolderOrNull() {
		String g = config.getProperty("gameFolder", "");
		return g.isEmpty() ? null : new File(g);
	}

	private JFileChooser chooser() {
		String last = config.getProperty("lastFolder");
		File dir = last != null ? new File(last) : new File(System.getProperty("user.home"),
				"Documents" + File.separator + "KONAMI" + File.separator + "Pro Evolution Soccer 2013" + File.separator + "save");
		return new JFileChooser(dir.isDirectory() ? dir : null);
	}

	private void openDialog() {
		if (!confirmLoseChanges()) return;
		String lastEdit = config.getProperty("lastEditFile", "");
		if (lastEdit.isEmpty()) {
			File def = new File(System.getProperty("user.home"),
					"Documents" + File.separator + "KONAMI" + File.separator + "Pro Evolution Soccer 2013"
							+ File.separator + "save" + File.separator + "EDIT.bin");
			if (def.isFile()) lastEdit = def.getPath();
		}
		final javax.swing.JTextField editField = new javax.swing.JTextField(lastEdit, 38);
		final javax.swing.JTextField gameField = new javax.swing.JTextField(config.getProperty("gameFolder", ""), 38);

		javax.swing.JButton browseEdit = new javax.swing.JButton("Browse...");
		browseEdit.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File cur = new File(editField.getText().trim());
				JFileChooser fc = cur.getParentFile() != null && cur.getParentFile().isDirectory()
						? new JFileChooser(cur.getParentFile()) : chooser();
				fc.setDialogTitle("Select EDIT.bin");
				if (fc.showOpenDialog(Editor.this) == JFileChooser.APPROVE_OPTION) {
					editField.setText(fc.getSelectedFile().getPath());
				}
			}
		});
		javax.swing.JButton browseGame = new javax.swing.JButton("Browse...");
		browseGame.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File cur = new File(gameField.getText().trim());
				JFileChooser fc = new JFileChooser(cur.isDirectory() ? cur : null);
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				fc.setDialogTitle("Select PES 2013 game folder (with img\\ and kitserver)");
				if (fc.showOpenDialog(Editor.this) == JFileChooser.APPROVE_OPTION) {
					gameField.setText(fc.getSelectedFile().getPath());
				}
			}
		});

		javax.swing.JPanel p = new javax.swing.JPanel(new java.awt.GridBagLayout());
		java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
		c.insets = new java.awt.Insets(4, 4, 4, 4);
		c.anchor = java.awt.GridBagConstraints.WEST;

		c.gridx = 0; c.gridy = 0; p.add(new JLabel("EDIT.bin file:"), c);
		c.gridx = 1; c.fill = java.awt.GridBagConstraints.HORIZONTAL; c.weightx = 1; p.add(editField, c);
		c.gridx = 2; c.fill = java.awt.GridBagConstraints.NONE; c.weightx = 0; p.add(browseEdit, c);

		c.gridx = 0; c.gridy = 1; p.add(new JLabel("Game folder:"), c);
		c.gridx = 1; c.fill = java.awt.GridBagConstraints.HORIZONTAL; c.weightx = 1; p.add(gameField, c);
		c.gridx = 2; c.fill = java.awt.GridBagConstraints.NONE; c.weightx = 0; p.add(browseGame, c);

		c.gridx = 0; c.gridy = 2; c.gridwidth = 3;
		JLabel hint = new JLabel("<html><i>Game folder (optional) is used to read emblems, league logos, league tables, and kitserver GDB.</i></html>");
		p.add(hint, c);

		Object[] opts = { "Open", "Create EDIT.bin...", "Cancel" };
		while (true) {
			int r = JOptionPane.showOptionDialog(this, p, "Open PES 2013", JOptionPane.DEFAULT_OPTION,
					JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
			if (r == 1) {
				String g = gameField.getText().trim();
				File created = EditCreator.run(this, g.isEmpty() ? gameFolderOrNull() : new File(g));
				if (created != null) editField.setText(created.getPath());
				continue;
			}
			if (r != 0) return;
			File ef = new File(editField.getText().trim());
			if (!ef.isFile()) {
				int c2 = JOptionPane.showConfirmDialog(this, "There is no EDIT.bin at that path.\nCreate one now?",
						"Open PES 2013", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
				if (c2 == JOptionPane.YES_OPTION) {
					String g = gameField.getText().trim();
					File created = EditCreator.run(this, g.isEmpty() ? gameFolderOrNull() : new File(g));
					if (created != null) editField.setText(created.getPath());
				}
				continue;
			}
			String gs = gameField.getText().trim();
			if (!gs.isEmpty()) {
				if (!applyGameFolder(new File(gs), false)) continue;
			}
			open(ef);
			return;
		}
	}

	public void open(File f) {
		try {
			file = EditFile.load(f);
			boolean hasLib = file.loadLibertadores(gameFolder(false));
			config.setProperty("lastFolder", f.getParent() == null ? "." : f.getParent());
			config.setProperty("lastEditFile", f.getPath());
			saveConfig();
			teamPanel.setFile(file);
			transferPanel.setFile(file);
			cupPanel.setFile(file);
			tabs.setEnabled(true);
			int libTeams = 0, libPlayers = 0;
			for (SpecialTeams st : file.libertadoresList) {
				libTeams += st.teams.size();
				libPlayers += st.playerList.size();
			}
			String libNote = "";
			if (hasLib) {
				libNote = file.libertadoresList.size() > 1
						? " + " + libTeams + " Copa Libertadores 2012 & 2013 (" + libPlayers + " players, DLC 6.0)"
						: " + " + libTeams + " Copa Libertadores (" + libPlayers + " players)";
			}
			status.setText(" " + f.getPath() + "   " + file.players.size() + " players, " + (file.teams.size() - libTeams)
					+ " teams" + libNote
					+ (file.wasEncrypted ? "" : "   (file was not encrypted)"));
			updateTitle();
		} catch (Exception e) {
			JOptionPane.showMessageDialog(this, "Could not open " + f.getName() + ":\n" + e.getMessage(), "Error",
					JOptionPane.ERROR_MESSAGE);
		}
	}

	private void updateTitle() {
		setTitle("PES Editor 2013 AIo " + VERSION + (file == null ? "" : " - " + file.file.getName()
				+ (file.isModified() ? " *" : "")));
	}

	/** Session preference for saving Copa Libertadores changes: 0 = ask, 1 = afs2fs, 2 = direct to dt04.img. */
	private int libSaveMode = 0;

	private void save(File dest) {
		if (file == null) return;
		if (dest == null) {
			saveAs();
			return;
		}
		try {
			boolean saveEdit = file.isEditModified() || !dest.equals(file.file) || !file.isLibertadoresModified();
			if (saveEdit) file.save(dest, true);
			StringBuilder msg = new StringBuilder();
			if (saveEdit) msg.append(" Saved ").append(dest.getPath()).append(" (backup .bak-<date> made first).");
			if (file.isLibertadoresModified()) {
				String libRes = saveLibertadores();
				if (libRes != null) msg.append(msg.length() > 0 ? "  " : " ").append(libRes);
			}
			status.setText(msg.toString());
			updateTitle();
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "Could not save:\n" + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	/**
	 * Saves Copa Libertadores changes after informing the user of both options:
	 * 1) Kitserver (afs2fs) — recommended, leaves dt04.img untouched;
	 * 2) Direct to img\dt04.img — works without Kitserver, makes automatic backups in editor-img-backups\dt04.img\.
	 */
	private String saveLibertadores() throws IOException {
		java.util.List<SpecialTeams> dirty = new java.util.ArrayList<SpecialTeams>();
		for (SpecialTeams st : file.libertadoresList) {
			if (st.isModified()) dirty.add(st);
		}
		if (dirty.isEmpty()) return null;
		SpecialTeams first = dirty.get(0);
		boolean hasKs = first.canWrite();
		int mode = libSaveMode;
		if (mode == 1 && !hasKs) mode = 0;
		if (mode == 0) {
			javax.swing.JCheckBox remember = new javax.swing.JCheckBox("Remember my choice for this session", false);
			String imgTarget = first.imgName;
			String html = "<html><body style='width:480px'>"
					+ "<b>How do you want to save Copa Libertadores changes?</b><br><br>"
					+ "Copa Libertadores teams are not in EDIT.bin — the game reads them from <tt>" + imgTarget + "</tt> "
					+ "(dt04.img on 1.00; dt0f.img on 1.04 + DLC 6.0). You have two options:<br><br>"
					+ "<b>1. Kitserver (afs2fs) — Recommended" + (hasKs ? " (detected)" : " (not installed)") + ":</b><br>"
					+ "Leaves <tt>" + imgTarget + "</tt> untouched and writes loose override files in kitserver. "
					+ "Safest option and compatible with patches." + (hasKs ? "" : " Kitserver comes bundled in <i>Tools &gt; Kitserver</i>.") + "<br><br>"
					+ "<b>2. Write directly to " + imgTarget + " (No Kitserver):</b><br>"
					+ "Replaces only the modified entries inside <tt>" + first.imgFile.getPath() + "</tt> so the game loads them without Kitserver. "
					+ "An automatic backup is saved in <tt>editor-img-backups\\" + imgTarget + "\\</tt> with the original entries."
					+ "</body></html>";
			Object[] content = { new JLabel(html), remember };
			Object[] opts = hasKs
					? new Object[] { "Kitserver (afs2fs)", "Write directly to " + imgTarget, "Cancel" }
					: new Object[] { "Install Kitserver...", "Write directly to " + imgTarget, "Cancel" };
			int r = JOptionPane.showOptionDialog(this, content, "Save Copa Libertadores (" + imgTarget + ")",
					JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
			if (r == 0) {
				if (hasKs) {
					mode = 1;
				} else {
					KitserverDialog.show(this);
					return "Copa Libertadores changes kept in memory (save again after attaching Kitserver).";
				}
			} else if (r == 1) {
				mode = 2;
			} else {
				return "Copa Libertadores changes not saved yet (kept in memory).";
			}
			if (remember.isSelected()) libSaveMode = mode;
		}
		int total = 0;
		for (SpecialTeams st : dirty) {
			if (mode == 1) total += st.saveAll().size();
			else total += st.saveDirectToImg().size();
		}
		return mode == 1
				? "Copa Libertadores: saved " + total + " file(s) via Kitserver (afs2fs)."
				: "Copa Libertadores: wrote " + total + " entry/entries directly to " + first.imgName + " (backup in editor-img-backups).";
	}

	private void saveAs() {
		if (file == null) return;
		JFileChooser fc = chooser();
		fc.setSelectedFile(file.file);
		if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) save(fc.getSelectedFile());
	}

	private boolean confirmLoseChanges() {
		if (file == null || !file.isModified()) return true;
		int r = JOptionPane.showConfirmDialog(this, "There are unsaved changes. Save them first?", "Unsaved changes",
				JOptionPane.YES_NO_CANCEL_OPTION);
		if (r == JOptionPane.YES_OPTION) {
			save(file.file);
			return !file.isModified();
		}
		return r == JOptionPane.NO_OPTION;
	}

	/** Tools > Decrypt / Encrypt: works on any PES 2013 save file and writes a new file next to it. */
	private void cryptFile(boolean decrypt) {
		JFileChooser fc = chooser();
		fc.setDialogTitle(decrypt ? "File to decrypt" : "Decrypted file to encrypt");
		if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
		File in = fc.getSelectedFile();
		try {
			byte[] b = Files.readAllBytes(in.toPath());
			if (!Pes13Crypt.hasMagic(b)) throw new IOException("Not a PES 2013 save file.");
			byte[] out;
			File dest;
			if (decrypt) {
				if (Pes13Crypt.isPlain(b)) throw new IOException("This file is not encrypted.");
				Pes13Crypt.decrypt(b);
				out = b;
				dest = new File(in.getPath() + ".dec");
			} else {
				out = Pes13Crypt.encrypt(b);
				String n = in.getName().endsWith(".dec") ? in.getName().substring(0, in.getName().length() - 4)
						: in.getName() + ".enc";
				dest = new File(in.getParentFile(), n);
				if (dest.exists()) dest = new File(in.getParentFile(), n + ".enc");
			}
			FileOutputStream fo = new FileOutputStream(dest);
			fo.write(out);
			fo.close();
			JOptionPane.showMessageDialog(this, "Written: " + dest.getPath());
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Called by panels after a change. */
	public void changed() {
		updateTitle();
	}

	/** The kitserver GDB; when not set and ask is true, asks for the game folder. */
	public Gdb gdb(boolean ask) {
		String g = config.getProperty("gdbFolder");
		if (g != null && new File(g).isDirectory()) return new Gdb(new File(g));
		if (!ask) return null;
		JOptionPane.showMessageDialog(this, "Choose the PES 2013 game folder (the one with pes2013.exe and the kitserver folder).");
		return chooseGameFolder() ? gdb(false) : null;
	}

	private boolean chooseGameFolder() {
		String g = config.getProperty("gameFolder");
		JFileChooser fc = new JFileChooser(g == null ? null : new File(g));
		fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		fc.setDialogTitle("PES 2013 game folder");
		if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return false;
		return applyGameFolder(fc.getSelectedFile(), true);
	}

	private boolean applyGameFolder(File folder, boolean refreshPanels) {
		File gdb = Gdb.find(folder);
		boolean img = new File(folder, "img").isDirectory();
		if (gdb == null && !img) {
			JOptionPane.showMessageDialog(this, "This does not look like the PES 2013 folder (no img folder and no kitserver\\GDB):\n"
					+ folder.getPath(), "Game folder", JOptionPane.WARNING_MESSAGE);
			return false;
		}
		config.setProperty("gameFolder", folder.getPath());
		emblemTried = false;
		emblemPack = null;
		if (gdb != null) config.setProperty("gdbFolder", gdb.getPath());
		else config.remove("gdbFolder");
		saveConfig();
		status.setText(" Game folder: " + folder.getPath() + (gdb != null ? "   Kitserver GDB: " + gdb.getPath() : "   (no kitserver GDB)"));
		Kitserver ks = new Kitserver(folder);
		if (refreshPanels && Kitserver.bundled() && !ks.installed() && ks.attachedFolder() == null && new File(folder, "img").isDirectory()
				&& JOptionPane.showConfirmDialog(this, "This game folder has no kitserver. The editor needs it to put emblems, kits and names\n"
						+ "in the game without changing the .img files, and it comes with the editor.\n\n"
						+ "Install kitserver now? (Then you only attach it once in its manager.)", "Kitserver",
						JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
			SwingUtilities.invokeLater(new Runnable() {
				public void run() {
					KitserverDialog.show(Editor.this);
				}
			});
		}
		if (refreshPanels && file != null) {
			file.loadLibertadores(folder);
			teamPanel.reloadLeagues();
			teamPanel.refresh();
			transferPanel.setFile(file);
			cupPanel.refresh();
		}
		return true;
	}

	private EmblemPack emblemPack;
	private String emblemProblem;
	private boolean emblemTried;

	/** The game's emblem pack (loaded once), or null; emblemsProblem() says why. */
	public EmblemPack emblems() {
		if (emblemTried) return emblemPack;
		emblemTried = true;
		File g = gameFolder(false);
		if (g == null) {
			emblemProblem = "Set the game folder (Tools > Game folder) to see emblems.";
			emblemTried = false;
			return null;
		}
		try {
			emblemPack = new EmblemPack(g);
			if (!emblemPack.hasNames()) {
				emblemProblem = "The emblem pack (" + emblemPack.img + " entry " + emblemPack.entry + ") has no item names; use Tools > Textures.";
				emblemPack = null;
			} else {
				status.setText(" Emblems: " + emblemPack.count("emblem_") + " in " + emblemPack.source.getPath() + " (entry " + emblemPack.entry + ")");
			}
		} catch (IOException e) {
			emblemProblem = e.getMessage();
		}
		return emblemPack;
	}

	public String emblemsProblem() {
		return emblemProblem == null ? "" : emblemProblem;
	}

	/** The game folder (with img); when not set and ask is true, asks for it. */
	public File gameFolder(boolean ask) {
		String g = config.getProperty("gameFolder");
		if (g != null && new File(g, "img").isDirectory()) return new File(g);
		if (!ask) return null;
		JOptionPane.showMessageDialog(this, "Choose the PES 2013 game folder (the one with pes2013.exe and the img folder).");
		return chooseGameFolder() ? gameFolder(false) : null;
	}

	public File exportFolder() {
		String g = config.getProperty("exportFolder");
		return g == null ? null : new File(g);
	}

	public void setExportFolder(File f) {
		if (f == null) return;
		config.setProperty("exportFolder", f.getPath());
		saveConfig();
	}

	/**
	 * Opens the leagues.txt of the open EDIT.bin's folder (one per patch); when there is none yet, it is
	 * made from the groups in use, adding a group with the teams that are in no group.
	 */
	private void editLeagues() {
		File f = new File(file != null ? file.file.getParentFile() : Leagues.jarDir(), "leagues.txt");
		try {
			if (!f.exists()) {
				String src = teamPanel.leaguesSource();
				if (file != null) {
					Files.write(f.toPath(), teamPanel.leagues().toText(file, src).getBytes("UTF-8"));
				} else {
					InputStream in = Editor.class.getResourceAsStream("/editor/leagues.txt");
					Files.copy(in, f.toPath());
					in.close();
				}
			}
			JOptionPane.showMessageDialog(this, "Edit " + f.getPath() + "\nThen use Tools > Reload league groups.\n"
					+ "Each [Group] is followed by team IDs, one per line.");
			if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().open(f);
		} catch (Exception e) {
			JOptionPane.showMessageDialog(this, "Could not open " + f.getPath() + ":\n" + e.getMessage());
		}
	}

	private void loadConfig() {
		try {
			if (CONFIG.exists()) {
				FileInputStream in = new FileInputStream(CONFIG);
				config.load(in);
				in.close();
			}
		} catch (IOException e) {
			// ignore
		}
	}

	/** A remembered setting (editor properties file). */
	public String setting(String key) {
		return config.getProperty(key);
	}

	public void setSetting(String key, String value) {
		config.setProperty(key, value);
		saveConfig();
	}

	private void saveConfig() {
		try {
			FileOutputStream out = new FileOutputStream(CONFIG);
			config.store(out, "PES Editor 2013 AIo");
			out.close();
		} catch (IOException e) {
			// ignore
		}
	}

	public static void main(final String[] args) {
		SwingUtilities.invokeLater(new Runnable() {
			public void run() {
				try {
					UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
				} catch (Exception e) {
					// default look
				}
				final Editor ed = new Editor();
				ed.setVisible(true);
				if (args.length > 0) ed.open(new File(args[0]));
				else SwingUtilities.invokeLater(new Runnable() {
					public void run() {
						ed.openDialog();
					}
				});
			}
		});
	}
}
