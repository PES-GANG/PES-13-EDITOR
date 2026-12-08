package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Cups tab: domestic cups, continental/international cups, and club tournaments
 * (EDIT.bin / dt05 / dt06 name, ball ID, dt04.img logo PNG, and participant / eligible teams).
 */
public class CupPanel extends JPanel {
	private final JFrame owner;
	private EditFile file;
	private LeagueData data;
	private LeagueData.Entry current;
	private Leagues cachedLeagues;

	private final DefaultListModel<LeagueData.Entry> listModel = new DefaultListModel<LeagueData.Entry>();
	private final JList<LeagueData.Entry> list = new JList<LeagueData.Entry>(listModel);

	private final JTextField nameField = new JTextField(26);
	private final JSpinner ballSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 255, 1));
	private final JButton applyBtn = new JButton("Apply");
	private final JButton resetNameBtn = new JButton("Reset name");
	private final JLabel compInfo = new JLabel(" ");

	private final JLabel logoPreview = new JLabel("", JLabel.CENTER);
	private final JLabel logoInfo = new JLabel(" ");
	private final JButton exportLogoBtn = new JButton("Export PNG...");
	private final JButton importLogoBtn = new JButton("Import PNG...");
	private final JButton restoreLogoBtn = new JButton("Restore original");

	private final JLabel teamsInfo = new JLabel(" ");
	private final DefaultListModel<String> teamsModel = new DefaultListModel<String>();
	private final JList<String> teamsList = new JList<String>(teamsModel);
	private final JButton swapBtn = new JButton("Swap team with another league...");

	public CupPanel(JFrame owner) {
		super(new BorderLayout());
		this.owner = owner;

		for (LeagueData.Entry e : LeagueData.ENTRIES) {
			if (e.structStart < 0) listModel.addElement(e);
		}
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setCellRenderer(new DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
				LeagueData.Entry e = (LeagueData.Entry) v;
				String label = data == null ? e.defaultName : data.displayName(e);
				if (data != null && e.editIndex >= 0 && !data.getEditedName(e).isEmpty()
						&& !label.equalsIgnoreCase(e.defaultName)) {
					label = label + "  [" + e.defaultName + "]";
				}
				return super.getListCellRendererComponent(l, "  " + label, i, s, f);
			}
		});
		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				if (!e.getValueIsAdjusting()) showEntry(list.getSelectedValue());
			}
		});

		JPanel left = new JPanel(new BorderLayout());
		left.setBorder(BorderFactory.createTitledBorder("Cups and tournaments"));
		left.add(new JScrollPane(list), BorderLayout.CENTER);
		left.setPreferredSize(new Dimension(290, 500));

		JPanel settings = new JPanel(new BorderLayout(4, 4));
		settings.setBorder(BorderFactory.createTitledBorder("Cup (EDIT.bin / dt05 / dt06)"));
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT));
		row.add(new JLabel("Name"));
		row.add(nameField);
		row.add(new JLabel("Ball ID"));
		row.add(ballSpinner);
		applyBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyCup();
			}
		});
		resetNameBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				resetName();
			}
		});
		row.add(applyBtn);
		row.add(resetNameBtn);
		settings.add(row, BorderLayout.NORTH);
		settings.add(compInfo, BorderLayout.SOUTH);

		JPanel logoBox = new JPanel(new BorderLayout(8, 4));
		logoBox.setBorder(BorderFactory.createTitledBorder("Logo (PNG, dt04.img)"));
		logoPreview.setPreferredSize(new Dimension(144, 144));
		logoBox.add(logoPreview, BorderLayout.CENTER);
		JPanel logoBtns = new JPanel(new GridLayout(0, 1, 4, 4));
		exportLogoBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				exportLogo();
			}
		});
		importLogoBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				importLogo();
			}
		});
		restoreLogoBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				restoreLogo();
			}
		});
		logoBtns.add(exportLogoBtn);
		logoBtns.add(importLogoBtn);
		logoBtns.add(restoreLogoBtn);
		JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.LEFT));
		btnWrap.add(logoBtns);
		logoBox.add(btnWrap, BorderLayout.EAST);
		logoInfo.setFont(logoInfo.getFont().deriveFont(11f));
		logoBox.add(logoInfo, BorderLayout.SOUTH);

		JPanel topRight = new JPanel(new BorderLayout(6, 4));
		topRight.add(settings, BorderLayout.CENTER);
		topRight.add(logoBox, BorderLayout.EAST);

		JPanel teamsBox = new JPanel(new BorderLayout(4, 4));
		teamsBox.setBorder(BorderFactory.createTitledBorder("Teams in this cup / Eligible teams"));
		teamsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		teamsBox.add(teamsInfo, BorderLayout.NORTH);
		teamsBox.add(new JScrollPane(teamsList), BorderLayout.CENTER);
		swapBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				swapTeamInPairedLeague();
			}
		});
		JPanel teamsSouth = new JPanel(new FlowLayout(FlowLayout.LEFT));
		teamsSouth.add(swapBtn);
		teamsBox.add(teamsSouth, BorderLayout.SOUTH);

		JPanel right = new JPanel(new BorderLayout(6, 6));
		right.add(topRight, BorderLayout.NORTH);
		right.add(teamsBox, BorderLayout.CENTER);

		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
		left.setMinimumSize(new Dimension(230, 100));
		split.setDividerLocation(300);
		add(split, BorderLayout.CENTER);
	}

	private Editor ed() {
		return (Editor) owner;
	}

	public void setFile(EditFile f) {
		file = f;
		data = f == null ? null : new LeagueData(f);
		cachedLeagues = null;
		list.repaint();
		if (list.getSelectedIndex() < 0 && listModel.size() > 0) list.setSelectedIndex(0);
		else showEntry(list.getSelectedValue());
	}

	public void refresh() {
		cachedLeagues = null;
		list.repaint();
		showEntry(current != null ? current : list.getSelectedValue());
	}

	private Leagues continentGroups() {
		if (cachedLeagues == null) {
			File game = ed().gameFolder(false);
			Leagues l = Leagues.fromGame(game);
			cachedLeagues = l != null ? l : Leagues.load();
		}
		return cachedLeagues;
	}

	private void showEntry(LeagueData.Entry e) {
		current = e;
		if (e == null || file == null || data == null) {
			nameField.setText("");
			nameField.setEnabled(false);
			ballSpinner.setEnabled(false);
			applyBtn.setEnabled(false);
			resetNameBtn.setEnabled(false);
			compInfo.setText(" ");
			logoPreview.setIcon(null);
			logoInfo.setText(" ");
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
			teamsModel.clear();
			teamsInfo.setText(" ");
			swapBtn.setEnabled(false);
			return;
		}
		boolean editable = e.editIndex >= 0;
		boolean canRename = editable || LeagueText.supported(e);
		nameField.setEnabled(canRename);
		ballSpinner.setEnabled(editable);
		applyBtn.setEnabled(canRename);
		resetNameBtn.setEnabled(canRename);
		if (editable) {
			String edited = data.getEditedName(e);
			nameField.setText(edited.isEmpty() ? e.defaultName : edited);
			ballSpinner.setValue(data.getBallId(e));
			compInfo.setText(edited.isEmpty()
					? "  Using default game name (" + e.defaultName + "). Edit and click Apply (saved with File > Save)."
					: "  Edited in EDIT.bin (slot " + e.editIndex + ", default: " + e.defaultName + ").");
		} else if (canRename) {
			nameField.setText(e.defaultName);
			ballSpinner.setValue(0);
			compInfo.setText("  Menu text only (dt05/dt06, not stored in EDIT.bin). Edit and click Apply.");
		} else {
			nameField.setText(e.defaultName);
			ballSpinner.setValue(0);
			compInfo.setText("  Name is fixed in the game (not stored in EDIT.bin); logo can still be replaced via afs2fs.");
		}
		showLogo(e);
		showTeams(e);
	}

	private void showTeams(LeagueData.Entry e) {
		teamsModel.clear();
		swapBtn.setEnabled(false);

		// 1) Domestic cups: play with the exact clubs of their paired domestic league in EDIT.bin
		LeagueData.Entry paired = LeagueData.pairedLeague(e);
		if (paired != null) {
			for (int i = 0; i < paired.structSize; i++) {
				int id = data.teamIdAt(paired, i);
				Team t = file.teamById.get(id);
				String tn = id == 0 || id == 0xFFFF ? "(empty)" : (t != null ? t.getName() : "Team " + id);
				teamsModel.addElement(String.format("%2d.  %s   (%d)", i + 1, tn, id));
			}
			teamsInfo.setText("  Played by the " + paired.structSize + " clubs of " + data.displayName(paired)
					+ " (linked to its league structure in EDIT.bin — swap a club below to change both).");
			swapBtn.setEnabled(data.hasStructure());
			return;
		}

		// 2) International national-team cups (fixed continent groups from dt04.img #34)
		if (e.editIndex >= 18 && e.editIndex <= 22) {
			String[] keys;
			String desc;
			if (e.editIndex == 21) {
				keys = new String[] { "Europe" };
				desc = "European national teams";
			} else if (e.editIndex == 18) {
				keys = new String[] { "Africa" };
				desc = "African national teams";
			} else if (e.editIndex == 19) {
				keys = new String[] { "North and Central America", "South America" };
				desc = "North, Central & South American national teams";
			} else if (e.editIndex == 20) {
				keys = new String[] { "Asia and Oceania" };
				desc = "Asia & Oceania national teams";
			} else {
				keys = new String[] { "Europe", "Africa", "North and Central America", "South America", "Asia and Oceania" };
				desc = "all national teams";
			}
			Leagues lg = continentGroups();
			int n = 0;
			for (String k : keys) {
				List<Integer> ids = lg.groups.get(k);
				if (ids == null) continue;
				for (int id : ids) {
					Team t = file.teamById.get(id);
					if (t != null) teamsModel.addElement(String.format("%2d.  %s   (%d)  [%s]", ++n, t.getName(), id, k));
				}
			}
			teamsInfo.setText("  Played by " + desc + " (" + n + " teams; continent pools are fixed in dt04.img #34).");
			return;
		}

		// 3) Copa Libertadores 2012 & Copa Libertadores 2013 (#54)
		if (e.logoEntry == 54) {
			boolean want2013 = e.defaultName.contains("2013");
			SpecialTeams match = null;
			for (SpecialTeams st : file.libertadoresList) {
				if (want2013 && st.label.contains("2013")) { match = st; break; }
				if (!want2013 && !st.label.contains("2013")) { match = st; break; }
			}
			int n = 0;
			if (match != null) {
				for (Team t : match.teams) {
					teamsModel.addElement(String.format("%2d.  %s   (%d)", ++n, t.getName(), t.id));
				}
				teamsInfo.setText("  Played by the " + n + " teams of " + match.label + " (" + match.imgName + " #" + match.namesEntry + ").");
			} else {
				teamsInfo.setText(want2013
						? "  Copa Libertadores 2013 requires DLC 6.0 (dt0f.img #1994..2001) and Game folder set."
						: "  Played by the Copa Libertadores 2012 teams (set Game folder to load them from dt04.img / dt0f.img).");
			}
			return;
		}

		// 4) UEFA Champions League (#53), UEFA Europa League (#68), UEFA Super Cup (#69)
		if (e.logoEntry == 53 || e.logoEntry == 68 || e.logoEntry == 69) {
			// European club leagues: English(0), Ligue 1(1), Serie A(2), Eredivisie(3), Liga BBVA(4), Portugal(5), PES League(7), Other European(9)
			int[] euroLeagues = { 0, 1, 2, 3, 4, 5, 7, 9 };
			int n = 0;
			for (int idx : euroLeagues) {
				LeagueData.Entry le = LeagueData.ENTRIES[idx];
				String ln = data.displayName(le);
				for (int id : data.teamIds(le)) {
					Team t = file.teamById.get(id);
					if (t != null) teamsModel.addElement(String.format("%3d.  %s   (%d)  [%s]", ++n, t.getName(), id, ln));
				}
			}
			if (e.logoEntry == 69) {
				teamsInfo.setText("  Single match between UEFA Champions League & UEFA Europa League winners (" + n + " eligible European clubs).");
			} else {
				teamsInfo.setText("  Clubs qualify dynamically in Master League (or are selectable in Cup mode) from these " + n + " European clubs.");
			}
			return;
		}

		// 5) South American Championship (#73)
		if (e.logoEntry == 73) {
			LeagueData.Entry br = LeagueData.ENTRIES[6]; // Brazilian League
			int n = 0;
			for (int id : data.teamIds(br)) {
				Team t = file.teamById.get(id);
				if (t != null) teamsModel.addElement(String.format("%2d.  %s   (%d)  [%s]", ++n, t.getName(), id, data.displayName(br)));
			}
			for (SpecialTeams st : file.libertadoresList) {
				for (Team t : st.teams) {
					teamsModel.addElement(String.format("%2d.  %s   (%d)  [Libertadores]", ++n, t.getName(), t.id));
				}
			}
			teamsInfo.setText("  Master League South America continental club cup (" + n + " South American clubs eligible).");
			return;
		}

		// 6) KONAMI Cup (#70): open custom cup
		if (e.logoEntry == 70) {
			int n = 0;
			for (Team t : file.teams) {
				teamsModel.addElement(String.format("%3d.  %s   (%d)", ++n, t.getName(), t.id));
			}
			teamsInfo.setText("  Open custom cup: any club or national team in the game (" + n + " teams) can be chosen in-game.");
			return;
		}

		teamsInfo.setText("  Participant teams are managed dynamically by the game.");
	}

	private void swapTeamInPairedLeague() {
		LeagueData.Entry paired = LeagueData.pairedLeague(current);
		if (paired == null || data == null) return;
		int idx = teamsList.getSelectedIndex();
		if (idx < 0) {
			JOptionPane.showMessageDialog(owner, "Select a club in the list first.");
			return;
		}
		List<LeagueData.Entry> others = new ArrayList<LeagueData.Entry>();
		for (LeagueData.Entry e : LeagueData.ENTRIES) {
			if (e.structStart >= 0 && e != paired) others.add(e);
		}
		final JComboBox<LeagueData.Entry> leagueBox = new JComboBox<LeagueData.Entry>(others.toArray(new LeagueData.Entry[0]));
		leagueBox.setRenderer(new DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
				LeagueData.Entry e = (LeagueData.Entry) v;
				return super.getListCellRendererComponent(l, e == null ? "" : data.displayName(e), i, s, f);
			}
		});
		final DefaultListModel<String> otherModel = new DefaultListModel<String>();
		final JList<String> otherList = new JList<String>(otherModel);
		otherList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		final Runnable fillOther = new Runnable() {
			public void run() {
				otherModel.clear();
				LeagueData.Entry sel = (LeagueData.Entry) leagueBox.getSelectedItem();
				if (sel == null) return;
				for (int i = 0; i < sel.structSize; i++) {
					int id = data.teamIdAt(sel, i);
					Team t = file.teamById.get(id);
					String tn = id == 0 || id == 0xFFFF ? "(empty)" : (t != null ? t.getName() : "Team " + id);
					otherModel.addElement(String.format("%2d.  %s   (%d)", i + 1, tn, id));
				}
				if (otherModel.size() > 0) otherList.setSelectedIndex(0);
			}
		};
		leagueBox.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				fillOther.run();
			}
		});
		fillOther.run();

		JPanel p = new JPanel(new BorderLayout(4, 6));
		int idA = data.teamIdAt(paired, idx);
		Team teamA = file.teamById.get(idA);
		String nameA = teamA != null ? teamA.getName() : "Team " + idA;
		JPanel top = new JPanel(new BorderLayout(4, 4));
		top.add(new JLabel("Swap " + nameA + " (" + data.displayName(paired) + ") with:"), BorderLayout.NORTH);
		top.add(leagueBox, BorderLayout.SOUTH);
		p.add(top, BorderLayout.NORTH);
		JScrollPane sp = new JScrollPane(otherList);
		sp.setPreferredSize(new Dimension(360, 320));
		p.add(sp, BorderLayout.CENTER);

		if (JOptionPane.showConfirmDialog(owner, p, "Swap club in " + data.displayName(paired), JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
		LeagueData.Entry targetLeague = (LeagueData.Entry) leagueBox.getSelectedItem();
		int idxB = otherList.getSelectedIndex();
		if (targetLeague == null || idxB < 0) return;
		data.swapTeams(paired, idx, targetLeague, idxB);
		showTeams(current);
		teamsList.setSelectedIndex(idx);
		ed().changed();
	}

	private void showLogo(LeagueData.Entry e) {
		logoPreview.setIcon(null);
		if (e.logoEntry < 0) {
			logoPreview.setIcon(icon(null, 144));
			logoInfo.setText("No logo in dt04.img.");
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
			return;
		}
		File game = ed().gameFolder(false);
		if (game == null) {
			logoPreview.setIcon(icon(null, 144));
			logoInfo.setText("Set Game folder in File > Open.");
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
			return;
		}
		try {
			boolean[] ov = new boolean[1];
			byte[] tex = LeagueData.loadLogoTexture(game, e.logoEntry, ov);
			BufferedImage im = tex == null ? null : WeImage.decode(tex);
			logoPreview.setIcon(icon(im, 144));
			if (im != null) {
				logoInfo.setText("dt04.img #" + e.logoEntry + " (" + im.getWidth() + "x" + im.getHeight() + ", "
						+ (ov[0] ? "afs2fs" : "original") + ")");
			} else {
				logoInfo.setText("dt04.img #" + e.logoEntry + " (could not decode)");
			}
			exportLogoBtn.setEnabled(im != null);
			importLogoBtn.setEnabled(im != null && new Afs2fs(game).available());
			restoreLogoBtn.setEnabled(ov[0]);
		} catch (IOException ex) {
			logoPreview.setIcon(icon(null, 144));
			logoInfo.setText("Error: " + ex.getMessage());
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
		}
	}

	private void applyCup() {
		if (current == null || data == null) return;
		boolean editable = current.editIndex >= 0;
		if (!editable && !LeagueText.supported(current)) return;
		String newName = nameField.getText().trim();
		if (editable) {
			data.setName(current, newName);
			data.setBallId(current, ((Number) ballSpinner.getValue()).intValue());
		}
		String menuNote = LeagueText.syncWithPrompt(owner, ed().gameFolder(false), current, newName);
		list.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		if (editable) ed().changed();
	}

	private void resetName() {
		if (current == null || data == null) return;
		boolean editable = current.editIndex >= 0;
		if (!editable && !LeagueText.supported(current)) return;
		if (editable) data.setName(current, "");
		String menuNote = LeagueText.syncWithPrompt(owner, ed().gameFolder(false), current, "");
		list.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		if (editable) ed().changed();
	}

	private File choosePng(boolean save, String baseName) {
		JFileChooser fc = new JFileChooser(ed().exportFolder());
		fc.setFileFilter(new FileNameExtensionFilter("PNG images", "png"));
		if (save) fc.setSelectedFile(new File(fc.getCurrentDirectory(), baseName.replaceAll("[\\\\/:*?\"<>|]", "_") + ".png"));
		int r = save ? fc.showSaveDialog(owner) : fc.showOpenDialog(owner);
		if (r != JFileChooser.APPROVE_OPTION) return null;
		File f = fc.getSelectedFile();
		if (save && !f.getName().toLowerCase().endsWith(".png")) f = new File(f.getPath() + ".png");
		ed().setExportFolder(f.getParentFile());
		return f;
	}

	private void exportLogo() {
		if (current == null || current.logoEntry < 0) return;
		File game = ed().gameFolder(true);
		if (game == null) return;
		File dest = choosePng(true, data.displayName(current) + " logo");
		if (dest == null) return;
		try {
			byte[] tex = LeagueData.loadLogoTexture(game, current.logoEntry, null);
			BufferedImage im = WeImage.indexed(tex);
			ImageIO.write(im != null ? im : WeImage.decode(tex), "png", dest);
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void importLogo() {
		if (current == null || current.logoEntry < 0) return;
		File game = ed().gameFolder(true);
		if (game == null) return;
		File src = choosePng(false, "");
		if (src == null) return;
		try {
			BufferedImage im = ImageIO.read(src);
			if (im == null) throw new IOException(src.getName() + " is not an image.");
			im = ImageFit.prepare(owner, im);
			if (im == null) return;
			File out = LeagueData.importLogo(game, current, im);
			showLogo(current);
			JOptionPane.showMessageDialog(owner, "Logo written through afs2fs:\n" + out.getPath());
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, "Could not import logo:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void restoreLogo() {
		if (current == null || current.logoEntry < 0) return;
		File game = ed().gameFolder(false);
		if (game == null) return;
		if (JOptionPane.showConfirmDialog(owner, "Restore the previous/original logo for " + data.displayName(current) + "?",
				"Restore logo", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		try {
			LeagueData.restoreLogo(game, current.logoEntry);
			showLogo(current);
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private static ImageIcon icon(BufferedImage im, int size) {
		BufferedImage t = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = t.createGraphics();
		TextureBrowser.checker(g, size, size, 8);
		if (im != null) {
			double sc = Math.min((double) size / im.getWidth(), (double) size / im.getHeight());
			int w = (int) (im.getWidth() * sc), h = (int) (im.getHeight() * sc);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(im, (size - w) / 2, (size - h) / 2, w, h, null);
		}
		g.dispose();
		return new ImageIcon(t);
	}
}
