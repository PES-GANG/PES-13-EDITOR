package editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.DefaultTableModel;

/** Teams tab: names, short name, supporter and kit colours, and the squad. */
public class TeamPanel extends JPanel {
	private final JFrame owner;
	private EditFile file;
	private final DefaultListModel<Object> listModel = new DefaultListModel<Object>();
	private final JList<Object> list = new JList<Object>(listModel);
	private Leagues leagues = Leagues.load();
	private final JTextField search = new JTextField(12);
	private final JTextField name = new JTextField(22);
	private final JTextField shortName = new JTextField(4);
	private final JLabel info = new JLabel(" ");
	private final JPanel colours = new JPanel(new GridLayout(0, 1, 2, 2));
	private final PlayerTableModel squadModel = new PlayerTableModel();
	private final JTable squad = new JTable(squadModel);
	private Team current;
	private String currentGroup;
	private final java.awt.CardLayout rightCards = new java.awt.CardLayout();
	private final JPanel rightStack = new JPanel(rightCards);
	private final LeaguePanel leaguePanel;
	private boolean refilling; // the list is being rebuilt after a league change: keep the league panel as it is
	private final JLabel emblem = new JLabel("", JLabel.CENTER), flag = new JLabel("", JLabel.CENTER);
	private final JLabel emblemInfo = new JLabel(" ");
	private boolean loading;

	public TeamPanel(JFrame owner) {
		super(new BorderLayout());
		this.owner = owner;
		this.leaguePanel = new LeaguePanel(owner);
		this.leaguePanel.setOnLeagueChanged(new Runnable() {
			public void run() {
				String group = currentGroup;
				refilling = true;
				fill();
				if (group != null) list.setSelectedValue(group, false);
				refilling = false;
			}
		});
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
				if (v instanceof String) {
					String header = (String) v;
					String shown = header;
					if (file != null) {
						LeagueData ld = new LeagueData(file);
						String gn = leagues.gameName(header);
						LeagueData.Entry e = ld.findByGroupName(gn);
						if (e.editIndex >= 0 && header.equalsIgnoreCase(e.defaultName)) {
							String edName = ld.getEditedName(e);
							if (!edName.isEmpty()) shown = edName;
						}
					}
					JLabel h = (JLabel) super.getListCellRendererComponent(l, " " + shown, i, s, f);
					h.setFont(h.getFont().deriveFont(java.awt.Font.BOLD));
					if (!s) h.setBackground(new Color(225, 230, 240));
					h.setOpaque(true);
					return h;
				}
				Team t = (Team) v;
				return super.getListCellRendererComponent(l, "    " + t.getName() + "   (" + t.id + ")", i, s, f);
			}
		});
		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				if (e.getValueIsAdjusting() || refilling) return;
				Object v = list.getSelectedValue();
				if (v instanceof String) {
					currentGroup = (String) v;
					leaguePanel.showGroup(leagues.gameName(currentGroup));
					rightCards.show(rightStack, "league");
					return;
				}
				currentGroup = null;
				rightCards.show(rightStack, "team");
				show((Team) v);
			}
		});
		list.addMouseListener(new MouseAdapter() {
			public void mousePressed(MouseEvent e) {
				popup(e);
			}

			public void mouseReleased(MouseEvent e) {
				popup(e);
			}

			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2 && current != null) tactics();
			}
		});
		search.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				fill();
			}

			public void removeUpdate(DocumentEvent e) {
				fill();
			}

			public void changedUpdate(DocumentEvent e) {
				fill();
			}
		});
		JPanel left = new JPanel(new BorderLayout());
		JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT));
		sp.add(new JLabel("Search"));
		sp.add(search);
		left.add(sp, BorderLayout.NORTH);
		left.add(new JScrollPane(list), BorderLayout.CENTER);
		left.setPreferredSize(new Dimension(260, 500));

		JPanel names = new JPanel(new FlowLayout(FlowLayout.LEFT));
		names.add(new JLabel("Name"));
		names.add(name);
		names.add(new JLabel("Short"));
		names.add(shortName);
		JButton apply = new JButton("Apply");
		apply.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyNames();
			}
		});
		names.add(apply);
		JButton perLang = new JButton("Names per language...");
		perLang.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				editLanguages();
			}
		});
		names.add(perLang);
		JButton tacBtn = new JButton("Squad and tactics...");
		tacBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				tactics();
			}
		});
		JButton kitsBtn = new JButton("Kits...");
		kitsBtn.setToolTipText("Game kits (dt0c.img) and kitserver kits (GDB) in one window");
		kitsBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				kits();
			}
		});
		names.add(tacBtn);
		names.add(kitsBtn);

		JPanel top = new JPanel(new BorderLayout());
		top.add(names, BorderLayout.NORTH);
		top.add(info, BorderLayout.CENTER);
		colours.setBorder(BorderFactory.createTitledBorder("Colours (click to change)"));
		JPanel colEmb = new JPanel(new BorderLayout());
		colEmb.add(colours, BorderLayout.CENTER);
		colEmb.add(emblemBox(), BorderLayout.EAST);
		top.add(colEmb, BorderLayout.SOUTH);

		squad.setAutoCreateRowSorter(false);
		squad.getColumnModel().getColumn(1).setPreferredWidth(200);
		squad.addMouseListener(new MouseAdapter() {
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) editSelected();
			}
		});
		JPanel sqButtons = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JButton edit = new JButton("Edit player");
		edit.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				editSelected();
			}
		});
		JButton up = new JButton("Move up");
		up.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				move(-1);
			}
		});
		JButton down = new JButton("Move down");
		down.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				move(1);
			}
		});
		JButton faceBtn = new JButton("Face/hair (GDB)...");
		faceBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				face();
			}
		});
		JButton release = new JButton("Release player");
		release.setToolTipText("Takes the player out of all his teams (he becomes a free agent). A starter is replaced by the best substitute.");
		release.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				releaseSelected();
			}
		});
		JButton expP = new JButton("Export player...");
		expP.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				exportPlayer();
			}
		});
		JButton impP = new JButton("Import player...");
		impP.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				importPlayer();
			}
		});
		sqButtons.add(edit);
		sqButtons.add(up);
		sqButtons.add(down);
		sqButtons.add(faceBtn);
		sqButtons.add(release);
		sqButtons.add(expP);
		sqButtons.add(impP);
		squad.setToolTipText("Squad order = order in the game (first 11 = starters). Double-click the No. to change it.");
		JPanel sqPanel = new JPanel(new BorderLayout());
		sqPanel.setBorder(BorderFactory.createTitledBorder("Squad"));
		sqPanel.add(new JScrollPane(squad), BorderLayout.CENTER);
		sqPanel.add(sqButtons, BorderLayout.SOUTH);

		JPanel right = new JPanel(new BorderLayout());
		right.add(top, BorderLayout.NORTH);
		right.add(sqPanel, BorderLayout.CENTER);
		rightStack.add(right, "team");
		rightStack.add(leaguePanel, "league");
		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, rightStack);
		left.setMinimumSize(new Dimension(220, 100));
		split.setDividerLocation(280);
		add(split, BorderLayout.CENTER);
	}

	public void setFile(EditFile f) {
		file = f;
		leaguePanel.setFile(f);
		leagues = Leagues.load(f.file.getParentFile(), ed().gameFolder(false));
		fill();
	}

	private void fill() {
		listModel.clear();
		if (file == null) return;
		String s = search.getText().trim().toLowerCase();
		for (java.util.Map.Entry<String, java.util.List<Team>> g : leagues.arrange(file).entrySet()) {
			boolean header = false;
			for (Team t : g.getValue()) {
				if (s.isEmpty() || t.getName().toLowerCase().contains(s) || String.valueOf(t.id).equals(s)
						|| g.getKey().toLowerCase().contains(s)) {
					if (!header) listModel.addElement(g.getKey());
					header = true;
					listModel.addElement(t);
				}
			}
		}
		if (current != null && listModel.contains(current)) list.setSelectedValue(current, true);
	}

	public void refresh() {
		list.repaint();
		if (currentGroup != null) leaguePanel.refresh();
		else show(current);
	}

	private void show(Team t) {
		current = t;
		loading = true;
		colours.removeAll();
		if (t == null) {
			name.setText("");
			shortName.setText("");
			info.setText(" ");
			squadModel.showList(new java.util.ArrayList<Player>(), null);
		} else {
			name.setText(t.getName(0));
			shortName.setText(t.getShortName());
			name.setEnabled(t.nameAdr >= 0);
			shortName.setEnabled(t.nameAdr >= 0);
			info.setText("  Team ID " + t.id
					+ (t.isLibertadores() ? "  [" + t.special.label + " · " + t.special.imgName + " — saved via Kitserver afs2fs or directly to " + t.special.imgName + "]" : "")
					+ "   players " + t.size() + "/32"
					+ (t.hasKits() ? "   kit texture base " + t.getKitTextureBase() : "   (no kit record)"));
			if (t.nameAdr >= 0) colours.add(colourRow("Supporters", 3, -1, false));
			if (t.hasKits()) {
				for (int k = 0; k < 3; k++) {
					colours.add(colourRow(Team.KIT_NAMES[k] + " shirt", 5, k, false));
					colours.add(colourRow(Team.KIT_NAMES[k] + " shorts", 4, k, true));
				}
			}
			squadModel.showTeam(t, null);
		}
		showEmblem();
		colours.revalidate();
		colours.repaint();
		loading = false;
	}

	private JPanel colourRow(String label, int n, final int kit, final boolean shorts) {
		JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
		JLabel l = new JLabel(label);
		l.setPreferredSize(new Dimension(120, 18));
		r.add(l);
		for (int i = 0; i < n; i++) {
			final int k = i;
			final JButton b = new JButton();
			b.setPreferredSize(new Dimension(28, 18));
			b.setBackground(get(kit, shorts, k));
			b.setOpaque(true);
			b.setBorderPainted(true);
			b.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					Color c = JColorChooser.showDialog(owner, "Colour", get(kit, shorts, k));
					if (c != null) {
						set(kit, shorts, k, c);
						b.setBackground(get(kit, shorts, k));
					}
				}
			});
			r.add(b);
		}
		return r;
	}

	private Color get(int kit, boolean shorts, int i) {
		if (kit < 0) return current.getSupporterColor(i);
		return shorts ? current.getShortsColor(kit, i) : current.getShirtColor(kit, i);
	}

	private void set(int kit, boolean shorts, int i, Color c) {
		if (kit < 0) current.setSupporterColor(i, c);
		else if (shorts) current.setShortsColor(kit, i, c);
		else current.setShirtColor(kit, i, c);
		ed().changed();
	}

	private void applyNames() {
		if (current == null || loading || current.nameAdr < 0) return;
		String n = name.getText().trim();
		if (!n.isEmpty() && !n.equals(current.getName(0))) current.setLatinNames(n);
		String s = shortName.getText().trim();
		if (!s.equals(current.getShortName())) current.setShortName(s);
		list.repaint();
		ed().changed();
	}

	private void editLanguages() {
		if (current == null || current.nameAdr < 0) return;
		DefaultTableModel m = new DefaultTableModel(new Object[] { "Language", "Name" }, 0) {
			public boolean isCellEditable(int r, int c) {
				return c == 1;
			}
		};
		for (int i = 0; i < EditFile.LANGS; i++) m.addRow(new Object[] { i + " " + Team.LANG_NAMES[i], current.getName(i) });
		JTable t = new JTable(m);
		t.getColumnModel().getColumn(1).setPreferredWidth(300);
		JScrollPane sp = new JScrollPane(t);
		sp.setPreferredSize(new Dimension(460, 360));
		if (JOptionPane.showConfirmDialog(owner, sp, "Names of " + current.getName(), JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
			if (t.isEditing()) t.getCellEditor().stopCellEditing();
			for (int i = 0; i < EditFile.LANGS; i++) {
				String v = String.valueOf(m.getValueAt(i, 1));
				if (!v.equals(current.getName(i))) current.setName(i, v);
			}
			show(current);
			list.repaint();
			ed().changed();
		}
	}

	private void editSelected() {
		int r = squad.getSelectedRow();
		if (r < 0) return;
		Player p = squadModel.getPlayer(r);
		if (PlayerDialog.edit(owner, p)) {
			show(current);
			ed().changed();
		}
	}

	private void move(int d) {
		int r = squad.getSelectedRow();
		if (r < 0 || current == null) return;
		int slot = squadModel.getSlot(r);
		int other = slot + d;
		if (other < 0 || other >= EditFile.SQUAD_MAX || current.playerId(other) == 0) return;
		current.swapSlots(slot, other);
		squadModel.showTeam(current, null);
		squad.getSelectionModel().setSelectionInterval(r + d, r + d);
		ed().changed();
	}

	public void reloadLeagues() {
		leagues = Leagues.load(file == null ? null : file.file.getParentFile(), ed().gameFolder(false));
		fill();
	}

	/** The groups shown now in the team list. */
	Leagues leagues() {
		return leagues;
	}

	public String leaguesSource() {
		return leagues.source;
	}

	private Editor ed() {
		return (Editor) owner;
	}

	private void popup(MouseEvent e) {
		if (!e.isPopupTrigger()) return;
		int i = list.locationToIndex(e.getPoint());
		if (i < 0 || !(listModel.get(i) instanceof Team)) return;
		list.setSelectedIndex(i);
		javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
		m.add(menuItem("Squad and tactics...", new Runnable() {
			public void run() {
				tactics();
			}
		}));
		m.add(menuItem("Kits (GDB)...", new Runnable() {
			public void run() {
				kits();
			}
		}));
		m.addSeparator();
		m.add(menuItem("Export team...", new Runnable() {
			public void run() {
				exportTeam();
			}
		}));
		m.add(menuItem("Import team here...", new Runnable() {
			public void run() {
				importTeam();
			}
		}));
		m.show(list, e.getX(), e.getY());
	}

	private javax.swing.JMenuItem menuItem(String text, final Runnable r) {
		javax.swing.JMenuItem i = new javax.swing.JMenuItem(text);
		i.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				r.run();
			}
		});
		return i;
	}

	private void tactics() {
		if (current == null) return;
		TacticsDialog.show(owner, current);
		show(current);
		ed().changed();
	}

	private void kits() {
		if (current == null) return;
		GameKitsDialog.show(ed(), current);
	}

	private Player selectedPlayer() {
		int r = squad.getSelectedRow();
		if (r < 0) {
			JOptionPane.showMessageDialog(owner, "Select a player in the squad.");
			return null;
		}
		return squadModel.getPlayer(r);
	}

	private void face() {
		Player p = selectedPlayer();
		if (p == null) return;
		Gdb g = ed().gdb(true);
		if (g != null) GdbDialogs.face(owner, g, p);
	}

	private void releaseSelected() {
		Player p = selectedPlayer();
		if (p == null) return;
		java.util.List<Team> ts = file.teamsOf(p);
		StringBuilder names = new StringBuilder();
		for (Team t : ts) names.append(names.length() == 0 ? "" : ", ").append(t.getName());
		if (JOptionPane.showConfirmDialog(owner, "Take " + p.getName() + " out of " + names + "?\nHe becomes a free agent; "
				+ "if he was a starter, the best substitute takes his place.", "Release player", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		TeamIO.release(file, p);
		show(current);
		ed().changed();
	}

	private java.io.File chooseFile(String ext, boolean save, String name) {
		javax.swing.JFileChooser fc = new javax.swing.JFileChooser(ed().exportFolder());
		fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(ext.substring(1) + " files", ext.substring(1)));
		if (save) fc.setSelectedFile(new java.io.File(fc.getCurrentDirectory(), name.replaceAll("[\\\\/:*?\"<>|]", "_") + ext));
		int r = save ? fc.showSaveDialog(owner) : fc.showOpenDialog(owner);
		if (r != javax.swing.JFileChooser.APPROVE_OPTION) return null;
		java.io.File f = fc.getSelectedFile();
		if (save && !f.getName().toLowerCase().endsWith(ext)) f = new java.io.File(f.getPath() + ext);
		ed().setExportFolder(f.getParentFile());
		return f;
	}

	private void exportPlayer() {
		Player p = selectedPlayer();
		if (p == null) return;
		java.io.File f = chooseFile(TeamIO.PLAYER_EXT, true, p.getName());
		if (f == null) return;
		try {
			TeamIO.exportPlayer(p, ed().gdb(false), f);
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void importPlayer() {
		Player p = selectedPlayer();
		if (p == null) return;
		java.io.File f = chooseFile(TeamIO.PLAYER_EXT, false, "");
		if (f == null) return;
		if (JOptionPane.showConfirmDialog(owner, "Replace " + p.getName() + " (keeping his ID and his place in his teams) with the player in "
				+ f.getName() + "?", "Import player", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		try {
			JOptionPane.showMessageDialog(owner, TeamIO.importPlayer(f, p, ed().gdb(false)));
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
		show(current);
		ed().changed();
	}

	private void exportTeam() {
		if (current == null) return;
		java.io.File f = chooseFile(TeamIO.TEAM_EXT, true, current.getName());
		if (f == null) return;
		try {
			TeamIO.exportTeam(current, ed().gameFolder(false), ed().gdb(false), ed().emblems(), f);
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void importTeam() {
		if (current == null) return;
		java.io.File f = chooseFile(TeamIO.TEAM_EXT, false, "");
		if (f == null) return;
		javax.swing.JCheckBox n = new javax.swing.JCheckBox("Names, short name and supporter colours", true),
				em = new javax.swing.JCheckBox("Emblem / logo (emblem.png or emblem.bin)", true),
				k = new javax.swing.JCheckBox("Kit colours and kit textures (kits/*.png, dt0c.img, GDB)", true),
				t = new javax.swing.JCheckBox("Formation and tactics", true);
		java.io.File game = ed().gameFolder(false);
		boolean hasKs = game != null && new Afs2fs(game).available();
		javax.swing.JCheckBox direct = new javax.swing.JCheckBox(
				"Allow direct .img write for kit/emblem PNGs if Kitserver is not installed (with automatic backup)", !hasKs);
		Object[] msg = { "Import " + f.getName() + " over " + current.getName() + "?",
				"Existing players in this team are replaced in-place (extra players are created in empty slots, no free agents needed).",
				n, em, k, t, hasKs ? "Kitserver (afs2fs) detected: kit/emblem textures will be written via afs2fs." : direct };
		if (JOptionPane.showConfirmDialog(owner, msg, "Import team", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		try {
			JOptionPane.showMessageDialog(owner, TeamIO.importTeam(f, current, game, ed().gdb(false), ed().emblems(),
					n.isSelected(), em.isSelected(), k.isSelected(), t.isSelected(), !hasKs && direct.isSelected()));
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
		show(current);
		list.repaint();
		ed().changed();
	}

	// ---------------------------------------------------------------- emblems
	private JPanel emblemBox() {
		JPanel p = new JPanel(new BorderLayout(4, 2));
		p.setBorder(BorderFactory.createTitledBorder("Emblem (PNG)"));
		emblem.setPreferredSize(new Dimension(128, 128));
		flag.setPreferredSize(new Dimension(64, 64));
		JPanel imgs = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
		imgs.add(emblem);
		imgs.add(flag);
		p.add(imgs, BorderLayout.CENTER);
		JPanel b = new JPanel(new GridLayout(0, 1, 2, 2));
		JButton ex = new JButton("Export PNG...");
		ex.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				exportEmblem();
			}
		});
		JButton im = new JButton("Import PNG...");
		im.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				importEmblem();
			}
		});
		JButton fl = new JButton("Flag PNG...");
		fl.setToolTipText("Export or import the flag of a national team (flag_8080_<short name>)");
		fl.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				flagMenu((JButton) e.getSource());
			}
		});
		JButton rm = new JButton("Use game emblem");
		rm.setToolTipText("Takes away the edited emblem (EDIT.bin) so the team shows its own game emblem again");
		rm.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				removeEditedEmblem();
			}
		});
		b.add(ex);
		b.add(im);
		b.add(rm);
		b.add(fl);
		p.add(b, BorderLayout.EAST);
		emblemInfo.setFont(emblemInfo.getFont().deriveFont(10f));
		p.add(emblemInfo, BorderLayout.SOUTH);
		return p;
	}

	private static javax.swing.ImageIcon icon(java.awt.image.BufferedImage im, int size) {
		java.awt.image.BufferedImage t = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = t.createGraphics();
		TextureBrowser.checker(g, size, size, 8);
		if (im != null) {
			double sc = Math.min((double) size / im.getWidth(), (double) size / im.getHeight());
			int w = (int) (im.getWidth() * sc), h = (int) (im.getHeight() * sc);
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(im, (size - w) / 2, (size - h) / 2, w, h, null);
		}
		g.dispose();
		return new javax.swing.ImageIcon(t);
	}

	private void showEmblem() {
		emblem.setIcon(null);
		emblem.setToolTipText(null);
		flag.setIcon(null);
		flag.setToolTipText(null);
		flag.setVisible(false);
		if (current == null || file == null) {
			emblemInfo.setText(" ");
			return;
		}
		EditEmblems ee = new EditEmblems(file);
		EmblemPack ep = ed().emblems();
		int slot = ee.slotOf(current);
		int f = ep == null ? -1 : ep.flagItem(current.getShortName());
		if (slot >= 0) {
			emblem.setIcon(icon(ee.image(slot), 128));
			emblem.setToolTipText("Edited emblem " + slot + " of the EDIT.bin");
			emblemInfo.setText("Edited emblem " + slot + " (EDIT.bin, " + ee.usedSlots() + "/" + EditEmblems.SLOTS + ")");
			if (f >= 0) {
				flag.setIcon(icon(ep.image(f), 64));
				flag.setToolTipText(ep.pack.name(f));
				flag.setVisible(true);
			}
		} else {
			int g = ee.gameEmblemOf(current);
			Team other = file.teamById.get(g);
			String whose = g == current.id ? "" : " of " + (other != null ? other.getName() : "team " + g);
			int k = ep == null ? -1 : ep.emblemItem(g);
			if (k >= 0) {
				emblem.setIcon(icon(ep.image(k), 128));
				emblem.setToolTipText(ep.pack.name(k));
				emblemInfo.setText("Game emblem" + whose + " (" + ep.pack.name(k) + ")");
				if (f >= 0) {
					flag.setIcon(icon(ep.image(f), 64));
					flag.setToolTipText(ep.pack.name(f));
					flag.setVisible(true);
				}
			} else if (f >= 0) {
				// National team with no club emblem: show its flag directly in the main box (no empty box beside it)
				emblem.setIcon(icon(ep.image(f), 128));
				emblem.setToolTipText(ep.pack.name(f));
				emblemInfo.setText("National flag (" + ep.pack.name(f) + ")");
			} else {
				emblem.setIcon(icon(null, 128));
				emblemInfo.setText(ep == null ? "Set Game folder in File > Open" : "No game emblem (Import PNG -> EDIT.bin)");
			}
		}
	}

	private void exportEmblem() {
		if (current == null || file == null) return;
		EditEmblems ee = new EditEmblems(file);
		int slot = ee.slotOf(current);
		if (slot >= 0) {
			java.io.File f = chooseFile(".png", true, current.getName() + " emblem");
			if (f == null) return;
			try {
				javax.imageio.ImageIO.write(ee.image(slot), "png", f);
			} catch (java.io.IOException ex) {
				JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
			}
			return;
		}
		EmblemPack ep = ed().emblems();
		int k = ep == null ? -1 : ep.emblemItem(ee.gameEmblemOf(current));
		if (k < 0) {
			JOptionPane.showMessageDialog(owner, current.getName() + " uses the game's own emblem, which the editor cannot read yet.\n"
					+ "Import PNG gives the team an edited emblem (stored in the EDIT.bin, like option files do).");
			return;
		}
		exportTexture(ep, k, current.getName() + " emblem");
	}

	private void exportTexture(EmblemPack ep, int k, String base) {
		java.io.File f = chooseFile(".png", true, base);
		if (f == null) return;
		try {
			byte[] t = ep.texture(k);
			java.awt.image.BufferedImage im = WeImage.indexed(t);
			javax.imageio.ImageIO.write(im != null ? im : WeImage.decode(t), "png", f);
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private java.awt.image.BufferedImage readPng() {
		java.io.File f = chooseFile(".png", false, "");
		if (f == null) return null;
		try {
			java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(f);
			if (im == null) throw new java.io.IOException(f.getName() + " is not an image.");
			return im;
		} catch (java.io.IOException ex) {
			JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
			return null;
		}
	}

	/**
	 * Import PNG: by default into the EDIT.bin (an edited emblem, like option files). With a patch whose
	 * emblem pack is known (dt0f entry 2739), the user can choose to replace the pack's emblem instead.
	 */
	private void importEmblem() {
		if (current == null || file == null) return;
		if (current.nameAdr < 0) {
			JOptionPane.showMessageDialog(owner, current.getName() + " has no names record in this EDIT.bin, so it cannot point to an emblem.");
			return;
		}
		EmblemPack ep = ed().emblems();
		boolean toPack = false;
		if (current.isLibertadores()) {
			if (ep == null || !ep.afs2fs.available()) {
				JOptionPane.showMessageDialog(owner, "Copa Libertadores emblems are stored in the game emblem pack (dt04.img #77).\n"
						+ "Install kitserver (Tools > Kitserver) so the editor can write the replacement via afs2fs.",
						"Import emblem", JOptionPane.WARNING_MESSAGE);
				return;
			}
			toPack = true;
		} else if (ep != null && ep.afs2fs.available()) {
			Object[] opts = { "EDIT.bin (edited emblem)", "Game emblem pack (" + ep.img + " #" + ep.entry + ", afs2fs)", "Cancel" };
			int r = JOptionPane.showOptionDialog(owner, "Where should the new emblem of " + current.getName() + " go?\n\n"
					+ "EDIT.bin: like option files; saved with File > Save.\n"
					+ "Emblem pack: writes a replacement via afs2fs (never modifies the .img).", "Import emblem", JOptionPane.DEFAULT_OPTION,
					JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
			if (r != 0 && r != 1) return;
			toPack = r == 1;
		}
		java.awt.image.BufferedImage im = readPng();
		if (im != null) im = ImageFit.prepare(owner, im);
		if (im == null) return;
		if (toPack) {
			try {
				java.io.File out = ep.setEmblem(new EditEmblems(file).gameEmblemOf(current) >= 0 ? new EditEmblems(file).gameEmblemOf(current) : current.id, im);
				showEmblem();
				JOptionPane.showMessageDialog(owner, "Emblem written through afs2fs:\n" + out.getPath());
			} catch (java.io.IOException ex) {
				JOptionPane.showMessageDialog(owner, "Could not import:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
			}
			return;
		}
		EditEmblems ee = new EditEmblems(file);
		int slot = ee.importFor(current, im);
		if (slot < 0) {
			JOptionPane.showMessageDialog(owner, "All " + EditEmblems.SLOTS + " edited emblems are in use. Free one with \"Use game emblem\" on another team.");
			return;
		}
		showEmblem();
		ed().changed();
		JOptionPane.showMessageDialog(owner, current.getName() + " now uses edited emblem " + slot + " (128 x 128).\nIt stays in memory until File > Save.");
	}

	private void removeEditedEmblem() {
		if (current == null || file == null) return;
		EditEmblems ee = new EditEmblems(file);
		int g = ee.gameEmblemOf(current);
		if (g == current.id) {
			JOptionPane.showMessageDialog(owner, current.getName() + " already uses its own game emblem.");
			return;
		}
		if (JOptionPane.showConfirmDialog(owner, current.getName() + " will show its own game emblem again"
				+ (g < 0 ? " (the edited emblem is cleared if no other team uses it)." : " (instead of the one of team " + g + ")."),
				"Use game emblem", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		ee.removeFrom(current);
		showEmblem();
		ed().changed();
	}

	private void flagMenu(JButton src) {
		final EmblemPack ep = ed().emblems();
		if (current == null || ep == null) return;
		final int f = ep.flagItem(current.getShortName());
		if (f < 0) {
			JOptionPane.showMessageDialog(owner, "No flag_8080_" + current.getShortName() + " in the pack (flags are for national teams, by short name).");
			return;
		}
		javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
		m.add(menuItem("Export flag PNG...", new Runnable() {
			public void run() {
				exportTexture(ep, f, current.getName() + " flag");
			}
		}));
		m.add(menuItem("Import flag PNG...", new Runnable() {
			public void run() {
				java.awt.image.BufferedImage im = readPng();
				if (im == null) return;
				try {
					java.io.File out = ep.setTexture(f, im);
					showEmblem();
					JOptionPane.showMessageDialog(owner, "Flag replaced. Written through afs2fs:\n" + out.getPath());
				} catch (java.io.IOException ex) {
					JOptionPane.showMessageDialog(owner, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		}));
		m.show(src, 0, src.getHeight());
	}
}
