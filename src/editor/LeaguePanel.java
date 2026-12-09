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
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Right-side league/competition editor shown inside the Teams tab when a league/continent header row is clicked.
 * Edits competition name & ball ID (EDIT.bin), logo PNG (dt04.img via afs2fs), and club league structure (EDIT.bin).
 */
public class LeaguePanel extends JPanel {
	private final JFrame owner;
	private EditFile file;
	private LeagueData data;
	private LeagueData.Entry current;
	private boolean updatingCombo;
	private Runnable onLeagueChanged;

	private final JComboBox<LeagueData.Entry> compCombo = new JComboBox<LeagueData.Entry>(LeagueData.ENTRIES);
	private final JTextField nameField = new JTextField(24);
	private final JSpinner ballSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 255, 1));
	private final JButton applyBtn = new JButton("Apply");
	private final JButton resetNameBtn = new JButton("Reset name");
	private final JLabel compInfo = new JLabel(" ");

	private final JLabel logoPreview = new JLabel("", JLabel.CENTER);
	private final JLabel logoInfo = new JLabel(" ");
	private final JButton exportLogoBtn = new JButton("Export PNG...");
	private final JButton importLogoBtn = new JButton("Import PNG...");
	private final JButton restoreLogoBtn = new JButton("Restore original");

	private final DefaultListModel<String> teamsModel = new DefaultListModel<String>();
	private final JList<String> teamsList = new JList<String>(teamsModel);
	private final JButton upBtn = new JButton("Move up");
	private final JButton downBtn = new JButton("Move down");
	private final JButton swapBtn = new JButton("Swap with another league...");
	private final JButton sortBtn = new JButton("Sort A-Z");
	private final JButton sortAllBtn = new JButton("Sort all leagues A-Z");
	private final JButton menuBtn = new JButton("Use order in team selection...");
	private final JButton menuRestoreBtn = new JButton("Restore team selection");
	private final JLabel structInfo = new JLabel(" ");
	private int dragFrom = -1;

	public LeaguePanel(JFrame owner) {
		super(new BorderLayout(6, 6));
		this.owner = owner;

		compCombo.setRenderer(new DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
				LeagueData.Entry e = (LeagueData.Entry) v;
				String label = e == null ? "" : (data == null ? e.defaultName : data.displayName(e));
				if (e != null && data != null && e.editIndex >= 0 && !data.getEditedName(e).isEmpty()
						&& !label.equalsIgnoreCase(e.defaultName)) {
					label = label + "  [" + e.defaultName + "]";
				}
				return super.getListCellRendererComponent(l, label, i, s, f);
			}
		});
		compCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!updatingCombo) showEntry((LeagueData.Entry) compCombo.getSelectedItem());
			}
		});

		JPanel settings = new JPanel(new BorderLayout(4, 4));
		settings.setBorder(BorderFactory.createTitledBorder("League / Competition (EDIT.bin)"));
		JPanel rows = new JPanel(new GridLayout(2, 1, 2, 2));
		JPanel row0 = new JPanel(new FlowLayout(FlowLayout.LEFT));
		row0.add(new JLabel("Competition"));
		row0.add(compCombo);
		JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
		row1.add(new JLabel("Name"));
		row1.add(nameField);
		row1.add(new JLabel("Ball ID"));
		row1.add(ballSpinner);
		applyBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyCompetition();
			}
		});
		resetNameBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				resetName();
			}
		});
		row1.add(applyBtn);
		row1.add(resetNameBtn);
		rows.add(row0);
		rows.add(row1);
		settings.add(rows, BorderLayout.CENTER);
		settings.add(compInfo, BorderLayout.SOUTH);

		JPanel logoBox = new JPanel(new BorderLayout(6, 4));
		logoBox.setBorder(BorderFactory.createTitledBorder("Logo (PNG, dt04.img)"));
		logoPreview.setPreferredSize(new Dimension(128, 128));
		logoBox.add(logoPreview, BorderLayout.CENTER);
		JPanel logoBtns = new JPanel(new GridLayout(0, 1, 2, 2));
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
		logoBox.add(logoBtns, BorderLayout.EAST);
		logoInfo.setFont(logoInfo.getFont().deriveFont(10f));
		logoBox.add(logoInfo, BorderLayout.SOUTH);

		JPanel top = new JPanel(new BorderLayout(6, 4));
		top.add(settings, BorderLayout.CENTER);
		top.add(logoBox, BorderLayout.EAST);

		JPanel structPanel = new JPanel(new BorderLayout(4, 4));
		structPanel.setBorder(BorderFactory.createTitledBorder("League structure (EDIT.bin)"));
		teamsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		structPanel.add(structInfo, BorderLayout.NORTH);
		structPanel.add(new JScrollPane(teamsList), BorderLayout.CENTER);
		JPanel structBtns = new JPanel(new GridLayout(0, 3, 4, 4));
		upBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveTeam(-1);
			}
		});
		downBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveTeam(1);
			}
		});
		swapBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				swapWithAnotherLeague();
			}
		});
		structBtns.add(upBtn);
		structBtns.add(downBtn);
		structBtns.add(swapBtn);
		sortBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				sortTeams(false);
			}
		});
		sortAllBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				sortTeams(true);
			}
		});
		menuBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				writeMenu();
			}
		});
		menuRestoreBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				restoreMenu();
			}
		});
		JButton selectionBtn = new JButton("Add / remove teams...");
		selectionBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File game = ed().gameFolder(true);
				if (game == null || file == null) return;
				SelectionDialog.show(owner, game, file);
				if (onLeagueChanged != null) onLeagueChanged.run();
			}
		});
		structBtns.add(selectionBtn);
		structBtns.add(sortBtn);
		structBtns.add(sortAllBtn);
		structBtns.add(menuBtn);
		structBtns.add(menuRestoreBtn);
		structPanel.add(structBtns, BorderLayout.SOUTH);
		teamsList.addMouseListener(new java.awt.event.MouseAdapter() {
			public void mousePressed(java.awt.event.MouseEvent e) {
				dragFrom = teamsList.locationToIndex(e.getPoint());
			}

			public void mouseReleased(java.awt.event.MouseEvent e) {
				int from = dragFrom, to = teamsList.locationToIndex(e.getPoint());
				dragFrom = -1;
				if (data == null || current == null || current.structStart < 0 || from < 0 || to < 0 || from == to
						|| !teamsList.contains(e.getPoint())) return;
				data.moveTeam(current, from, to);
				structureChanged(to);
			}
		});
		// while dragging, keep the dragged club selected instead of following the mouse
		teamsList.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
			public void mouseDragged(java.awt.event.MouseEvent e) {
				if (dragFrom >= 0) teamsList.setSelectedIndex(dragFrom);
			}
		});

		add(top, BorderLayout.NORTH);
		add(structPanel, BorderLayout.CENTER);
	}

	private Editor ed() {
		return (Editor) owner;
	}

	public void setOnLeagueChanged(Runnable r) {
		onLeagueChanged = r;
	}

	public void setFile(EditFile f) {
		file = f;
		data = f == null ? null : new LeagueData(f);
		compCombo.repaint();
		showEntry(current != null ? current : LeagueData.ENTRIES[0]);
	}

	public void showGroup(String groupName) {
		if (data == null) return;
		LeagueData.Entry e = data.findByGroupName(groupName);
		updatingCombo = true;
		compCombo.setSelectedItem(e);
		updatingCombo = false;
		showEntry(e);
	}

	public void refresh() {
		compCombo.repaint();
		showEntry(current != null ? current : LeagueData.ENTRIES[0]);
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
			structInfo.setText(" ");
			upBtn.setEnabled(false);
			downBtn.setEnabled(false);
			swapBtn.setEnabled(false);
			sortBtn.setEnabled(false);
			sortAllBtn.setEnabled(false);
			menuBtn.setEnabled(false);
			menuRestoreBtn.setEnabled(false);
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
			compInfo.setText("  Name is fixed in the game (not stored in EDIT.bin).");
		}
		showLogo(e);
		showStructure(e);
	}

	private void showLogo(LeagueData.Entry e) {
		logoPreview.setIcon(null);
		if (e.logoEntry < 0) {
			logoPreview.setIcon(icon(null, 128));
			logoInfo.setText("No logo in dt04.img.");
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
			return;
		}
		File game = ed().gameFolder(false);
		if (game == null) {
			logoPreview.setIcon(icon(null, 128));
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
			logoPreview.setIcon(icon(im, 128));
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
			logoPreview.setIcon(icon(null, 128));
			logoInfo.setText("Error: " + ex.getMessage());
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
		}
	}

	private void showStructure(LeagueData.Entry e) {
		teamsModel.clear();
		boolean hasStruct = e.structStart >= 0 && e.structSize > 0;
		upBtn.setEnabled(hasStruct);
		downBtn.setEnabled(hasStruct);
		swapBtn.setEnabled(hasStruct);
		sortBtn.setEnabled(hasStruct);
		sortAllBtn.setEnabled(hasStruct);
		menuBtn.setEnabled(hasStruct);
		menuRestoreBtn.setEnabled(hasStruct);
		if (!hasStruct) {
			structInfo.setText("  Cups do not have a fixed club roster in EDIT.bin.");
			return;
		}
		structInfo.setText("  " + e.structSize + " club slots in EDIT.bin (drag to move, sort, or swap between leagues).");
		for (int i = 0; i < e.structSize; i++) {
			int id = data.teamIdAt(e, i);
			Team t = file.teamById.get(id);
			String tn = id == 0 || id == 0xFFFF ? "(empty)" : (t != null ? t.getName() : "Team " + id);
			teamsModel.addElement(String.format("%2d.  %s   (%d)", i + 1, tn, id));
		}
	}

	private void applyCompetition() {
		if (current == null || data == null) return;
		boolean editable = current.editIndex >= 0;
		if (!editable && !LeagueText.supported(current)) return;
		String newName = nameField.getText().trim();
		if (editable) {
			data.setName(current, newName);
			data.setBallId(current, ((Number) ballSpinner.getValue()).intValue());
		}
		String menuNote = LeagueText.syncWithPrompt(owner, ed().gameFolder(false), current, newName);
		compCombo.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		if (onLeagueChanged != null) onLeagueChanged.run();
		if (editable) ed().changed();
	}

	private void resetName() {
		if (current == null || data == null) return;
		boolean editable = current.editIndex >= 0;
		if (!editable && !LeagueText.supported(current)) return;
		if (editable) data.setName(current, "");
		String menuNote = LeagueText.syncWithPrompt(owner, ed().gameFolder(false), current, "");
		compCombo.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		if (onLeagueChanged != null) onLeagueChanged.run();
		if (editable) ed().changed();
	}

	private void moveTeam(int delta) {
		if (current == null || data == null || current.structStart < 0) return;
		int idx = teamsList.getSelectedIndex();
		if (idx < 0) return;
		int other = idx + delta;
		if (other < 0 || other >= current.structSize) return;
		data.swapTeams(current, idx, current, other);
		structureChanged(other);
	}

	/** Refreshes this list and the Teams list after the league table changed. */
	private void structureChanged(int select) {
		ed().changed();
		if (onLeagueChanged != null) onLeagueChanged.run();
		showStructure(current);
		if (select >= 0) {
			teamsList.setSelectedIndex(select);
			teamsList.ensureIndexIsVisible(select);
		}
	}

	private void sortTeams(boolean all) {
		if (current == null || data == null || current.structStart < 0 || !data.hasStructure()) return;
		if (all && JOptionPane.showConfirmDialog(owner, "Order the clubs of all the leagues by name?", "Sort all leagues",
				JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		boolean changed = false;
		if (all) {
			for (int k = 0; k < LeagueData.CLUB_LEAGUES; k++) changed |= data.sortByName(LeagueData.ENTRIES[k]);
		} else {
			changed = data.sortByName(current);
		}
		if (changed) {
			file.setModified();
			structureChanged(-1);
		}
	}

	private void writeMenu() {
		if (data == null) return;
		File game = ed().gameFolder(true);
		if (game == null) return;
		if (JOptionPane.showConfirmDialog(owner, "Write the club order of all the leagues into the game's team selection\n"
				+ "(through Kitserver afs2fs; the .img files are not touched)?\n\nAlso save the EDIT.bin with File > Save.",
				"Team selection", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		try {
			File out = data.writeSelectionMenu(game);
			JOptionPane.showMessageDialog(owner, "Written:\n" + out.getPath());
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void restoreMenu() {
		File game = ed().gameFolder(true);
		if (game == null) return;
		if (JOptionPane.showConfirmDialog(owner, "Restore the previous team selection?", "Team selection",
				JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		try {
			LeagueData.restoreLogo(game, Leagues.GAME_TABLE_ENTRY); // removes or reverts any dt04.img override
			new Afs2fs(game).remove("dt0f.img", GameTable.DLC_ENTRY);
			if (onLeagueChanged != null) onLeagueChanged.run();
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void swapWithAnotherLeague() {
		if (current == null || data == null || current.structStart < 0) return;
		int idx = teamsList.getSelectedIndex();
		if (idx < 0) {
			JOptionPane.showMessageDialog(owner, "Select a team in " + data.displayName(current) + " first.");
			return;
		}
		List<LeagueData.Entry> others = new ArrayList<LeagueData.Entry>();
		for (LeagueData.Entry e : LeagueData.ENTRIES) {
			if (e.structStart >= 0 && e != current) others.add(e);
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
		Runnable fillOther = new Runnable() {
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
		int idA = data.teamIdAt(current, idx);
		Team teamA = file.teamById.get(idA);
		String nameA = teamA != null ? teamA.getName() : "Team " + idA;
		JPanel top = new JPanel(new BorderLayout(4, 4));
		top.add(new JLabel("Swap " + nameA + " (" + data.displayName(current) + ") with:"), BorderLayout.NORTH);
		top.add(leagueBox, BorderLayout.SOUTH);
		p.add(top, BorderLayout.NORTH);
		JScrollPane sp = new JScrollPane(otherList);
		sp.setPreferredSize(new Dimension(360, 320));
		p.add(sp, BorderLayout.CENTER);

		if (JOptionPane.showConfirmDialog(owner, p, "Swap teams between leagues", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
		LeagueData.Entry targetLeague = (LeagueData.Entry) leagueBox.getSelectedItem();
		int idxB = otherList.getSelectedIndex();
		if (targetLeague == null || idxB < 0) return;
		data.swapTeams(current, idx, targetLeague, idxB);
		structureChanged(idx);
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
