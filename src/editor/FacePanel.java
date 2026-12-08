package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

/**
 * Face selector of Edit player > Appearance:
 * previews and assigns both in-game preset faces/hairs (dt0c/dt0f/dt0d + afs2fs, knowledge doc 28)
 * and kitserver GDB face/hair BINs (map.txt is written on OK; in-game face/hair IDs live in EDIT.bin).
 */
public class FacePanel extends JPanel {
	private final JFrame owner;
	private final Player p;
	private File gameFolder;
	private Afs2fs afs2fs;
	private Gdb gdb;

	private JTabbedPane sourceTabs;
	private JTextField gdbFace, gdbHair;
	private String oldFace = "", oldHair = "";
	private JSpinner faceIdSp, hairIdSp;
	private JCheckBox presetFaceCb, presetHairCb;
	private boolean updatingControls;

	private final FaceView view = new FaceView();
	private final JLabel note = new JLabel(" ");

	public FacePanel(JFrame owner, Player p) {
		super(new BorderLayout(6, 4));
		this.owner = owner;
		this.p = p;
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		initSources();
		if (gameFolder != null || gdb != null) build();
		else askFolder();
	}

	private void initSources() {
		if (owner instanceof Editor) {
			Editor ed = (Editor) owner;
			gameFolder = ed.gameFolder(false);
			gdb = ed.gdb(false);
			afs2fs = gameFolder != null ? new Afs2fs(gameFolder) : null;
		}
	}

	private void askFolder() {
		JButton choose = new JButton("Choose game folder...");
		choose.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!(owner instanceof Editor)) return;
				Editor ed = (Editor) owner;
				gameFolder = ed.gameFolder(true);
				gdb = ed.gdb(false);
				afs2fs = gameFolder != null ? new Afs2fs(gameFolder) : null;
				if (gameFolder == null && gdb == null) return;
				removeAll();
				build();
				revalidate();
				repaint();
			}
		});
		JPanel c = new JPanel(new FlowLayout());
		c.add(new JLabel("Choose the PES 2013 game folder (img\\ and/or kitserver\\GDB) to preview faces in 3D."));
		c.add(choose);
		add(c, BorderLayout.NORTH);
	}

	/** Writes GDB map.txt if the kitserver face or hair changed. Called by the player window's OK button. */
	public void commit() {
		if (gdb == null || gdbFace == null || gdbHair == null) return;
		String f = gdbFace.getText().trim(), h = gdbHair.getText().trim();
		if (f.equals(oldFace) && h.equals(oldHair)) return;
		try {
			gdb.setFace(p.getId(), f, h);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "Could not write map.txt:\n" + e.getMessage());
		}
	}

	private void build() {
		sourceTabs = new JTabbedPane();
		JPanel gameTab = buildGameTab();
		JPanel gdbTab = buildGdbTab();
		sourceTabs.addTab("Game faces (img)", gameTab);
		sourceTabs.addTab("Kitserver GDB", gdbTab);

		boolean hasGdbAssigned = !oldFace.isEmpty() || !oldHair.isEmpty();
		if (gameFolder == null && gdb != null) sourceTabs.setSelectedIndex(1);
		else if (hasGdbAssigned && gdb != null) sourceTabs.setSelectedIndex(1);
		else sourceTabs.setSelectedIndex(0);

		sourceTabs.addChangeListener(new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				refreshPreview();
			}
		});

		JButton resetBtn = new JButton("Reset view");
		resetBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				view.resetView();
			}
		});
		JPanel viewBar = new JPanel(new BorderLayout(4, 0));
		JLabel hint = new JLabel("Drag to orbit, scroll to zoom, double-click to reset.");
		hint.setFont(hint.getFont().deriveFont(11f));
		viewBar.add(hint, BorderLayout.CENTER);
		viewBar.add(resetBtn, BorderLayout.EAST);

		JPanel right = new JPanel(new BorderLayout(0, 4));
		right.add(view, BorderLayout.CENTER);
		right.add(viewBar, BorderLayout.SOUTH);

		add(sourceTabs, BorderLayout.CENTER);
		add(right, BorderLayout.EAST);
		add(note, BorderLayout.SOUTH);

		refreshPreview();
	}

	private JPanel buildGameTab() {
		JPanel panel = new JPanel(new BorderLayout(4, 4));
		panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		if (gameFolder == null) {
			panel.add(new JLabel("Set the game folder (with img\\dt0c.img) to preview in-game faces."), BorderLayout.NORTH);
			return panel;
		}

		int curFace = clamp(p.get("faceId"), 0, GameFaces.MAX_PRESET_ID);
		int curHair = clamp(p.get("hairId"), 0, GameFaces.MAX_PRESET_ID);
		faceIdSp = new JSpinner(new SpinnerNumberModel(curFace, 0, GameFaces.MAX_PRESET_ID, 1));
		hairIdSp = new JSpinner(new SpinnerNumberModel(curHair, 0, GameFaces.MAX_PRESET_ID, 1));
		presetFaceCb = new JCheckBox("Preset face", p.get("stdFace") == 1);
		presetFaceCb.setToolTipText("Checked = preset face in dt0c/dt0f (byte 218 bit 5 = 1); unchecked = Edit Mode build face.");
		presetHairCb = new JCheckBox("Preset hair", p.get("stdHair") == 1);
		presetHairCb.setToolTipText("Checked = preset hair in dt0c/dt0f (byte 167 bit 6 = 1); unchecked = standard hair 1-400 in dt0d.");

		ChangeListener idChange = new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				if (updatingControls) return;
				p.set("faceId", ((Number) faceIdSp.getValue()).intValue());
				p.set("hairId", ((Number) hairIdSp.getValue()).intValue());
				refreshPreview();
			}
		};
		ActionListener flagChange = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (updatingControls) return;
				p.set("stdFace", presetFaceCb.isSelected() ? 1 : 0);
				p.set("stdHair", presetHairCb.isSelected() ? 1 : 0);
				refreshPreview();
			}
		};
		faceIdSp.addChangeListener(idChange);
		hairIdSp.addChangeListener(idChange);
		presetFaceCb.addActionListener(flagChange);
		presetHairCb.addActionListener(flagChange);

		JPanel r1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		r1.add(new JLabel("Face ID:"));
		r1.add(faceIdSp);
		r1.add(presetFaceCb);
		JPanel r2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		r2.add(new JLabel("Hair ID:"));
		r2.add(hairIdSp);
		r2.add(presetHairCb);

		final List<GameFaces.PresetItem> catalog = GameFaces.catalog(p.file);
		final DefaultListModel<GameFaces.PresetItem> model = new DefaultListModel<GameFaces.PresetItem>();
		final JList<GameFaces.PresetItem> list = new JList<GameFaces.PresetItem>(model);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

		final JTextField search = new JTextField(14);
		final JCheckBox showUnnamed = new JCheckBox("Include unassigned", false);
		final Runnable fill = new Runnable() {
			public void run() {
				model.clear();
				String q = GdbDialogs.plain(search.getText().trim());
				boolean incUnnamed = showUnnamed.isSelected();
				for (GameFaces.PresetItem it : catalog) {
					if (!incUnnamed && it.ownerName.isEmpty() && q.isEmpty()) continue;
					if (!q.isEmpty()) {
						String hay = GdbDialogs.plain(it.toString());
						if (!hay.contains(q)) continue;
					}
					model.addElement(it);
				}
			}
		};
		fill.run();

		DocumentListener searchListener = new DocumentListener() {
			public void insertUpdate(DocumentEvent e) { fill.run(); }
			public void removeUpdate(DocumentEvent e) { fill.run(); }
			public void changedUpdate(DocumentEvent e) { fill.run(); }
		};
		search.getDocument().addDocumentListener(searchListener);
		showUnnamed.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				fill.run();
			}
		});

		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				GameFaces.PresetItem it = list.getSelectedValue();
				if (e.getValueIsAdjusting() || it == null) return;
				updatingControls = true;
				try {
					p.set("faceId", it.id);
					p.set("stdFace", 1);
					faceIdSp.setValue(it.id);
					presetFaceCb.setSelected(true);
					if (it.ownerHairId > 0) {
						int hid = clamp(it.ownerHairId, 0, GameFaces.MAX_PRESET_ID);
						p.set("hairId", hid);
						p.set("stdHair", it.ownerHairPreset ? 1 : 0);
						hairIdSp.setValue(hid);
						presetHairCb.setSelected(it.ownerHairPreset);
					}
				} finally {
					updatingControls = false;
				}
				refreshPreview();
			}
		});

		JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		sp.add(new JLabel("Filter:"));
		sp.add(search);
		sp.add(showUnnamed);

		JPanel top = new JPanel(new GridLayout(0, 1));
		top.add(r1);
		top.add(r2);
		top.add(sp);

		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(380, 250));
		panel.add(top, BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		return panel;
	}

	private JPanel buildGdbTab() {
		JPanel panel = new JPanel(new BorderLayout(4, 4));
		panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		if (gdb == null) {
			panel.add(new JLabel("No kitserver\\GDB\\faces folder found in the game folder."), BorderLayout.NORTH);
			return panel;
		}
		final Gdb g = gdb;
		gdbFace = new JTextField(24);
		gdbHair = new JTextField(24);
		try {
			String[] fh = g.face(p.getId());
			if (fh != null) {
				oldFace = fh[0];
				oldHair = fh[1];
				gdbFace.setText(oldFace);
				gdbHair.setText(oldHair);
			}
		} catch (IOException e) {
			JOptionPane.showMessageDialog(owner, e.getMessage());
		}

		final DefaultListModel<String> found = new DefaultListModel<String>();
		final JList<String> list = new JList<String>(found);
		final List<String> all = GdbDialogs.scan(g.faces());
		final JTextField search = new JTextField(14);
		final Runnable fill = new Runnable() {
			public void run() {
				found.clear();
				String q = search.getText().trim();
				for (String s : GdbDialogs.rank(all, q.isEmpty() ? p.getName() + " " + p.getShirtName() : q, !q.isEmpty())) {
					found.addElement(s);
				}
			}
		};
		fill.run();
		search.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				fill.run();
			}
		});
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				String s = list.getSelectedValue();
				if (e.getValueIsAdjusting() || s == null) return;
				if (GdbDialogs.isHair(s)) {
					gdbHair.setText(s);
				} else {
					gdbFace.setText(s);
					String h = GdbDialogs.matchingHair(all, s);
					gdbHair.setText(h == null || h.equalsIgnoreCase(s) ? "" : h);
				}
			}
		});

		DocumentListener preview = new DocumentListener() {
			public void insertUpdate(DocumentEvent e) { refreshPreview(); }
			public void removeUpdate(DocumentEvent e) { refreshPreview(); }
			public void changedUpdate(DocumentEvent e) { refreshPreview(); }
		};
		gdbFace.getDocument().addDocumentListener(preview);
		gdbHair.getDocument().addDocumentListener(preview);

		JButton clear = new JButton("Remove GDB face");
		clear.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				list.clearSelection();
				gdbFace.setText("");
				gdbHair.setText("");
			}
		});

		JPanel fields = new JPanel(new GridLayout(0, 1));
		fields.add(GdbDialogs.row("Face BIN", gdbFace, GdbDialogs.browse(this, g, gdbFace)));
		fields.add(GdbDialogs.row("Hair BIN", gdbHair, GdbDialogs.browse(this, g, gdbHair)));
		JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT));
		sp.add(new JLabel("Search (Enter):"));
		sp.add(search);
		sp.add(clear);
		fields.add(sp);

		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(380, 250));
		scroll.setToolTipText(g.faces().getPath());
		panel.add(fields, BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		return panel;
	}

	private void refreshPreview() {
		boolean preferGdb = sourceTabs != null && sourceTabs.getSelectedIndex() == 1;
		StringBuilder info = new StringBuilder();
		StringBuilder errs = new StringBuilder();
		FaceModel fModel = null, hModel = null;

		File gf = (preferGdb && gdb != null && gdbFace != null) ? existing(gdb, gdbFace.getText()) : null;
		File gh = (preferGdb && gdb != null && gdbHair != null) ? existing(gdb, gdbHair.getText()) : null;

		if (gf != null) {
			try {
				fModel = FaceModel.load(gf);
				info.append("Face: GDB ").append(gdbFace.getText().trim());
			} catch (IOException e) {
				errs.append(gf.getName()).append(": ").append(e.getMessage()).append(' ');
			}
		} else if (gameFolder != null) {
			int fid = p.get("faceId");
			boolean preset = p.get("stdFace") == 1;
			GameFaces.EntryRef fref = GameFaces.faceRef(fid, preset);
			if (fref != null) {
				try {
					fModel = GameFaces.load(gameFolder, afs2fs, fref);
					if (fModel != null) info.append("Face: ").append(fref).append(" (ID ").append(fid).append(')');
				} catch (IOException e) {
					errs.append(fref).append(": ").append(e.getMessage()).append(' ');
				}
			}
		}

		if (gh != null) {
			try {
				hModel = FaceModel.load(gh);
				if (info.length() > 0) info.append("  |  ");
				info.append("Hair: GDB ").append(gdbHair.getText().trim());
			} catch (IOException e) {
				errs.append(gh.getName()).append(": ").append(e.getMessage()).append(' ');
			}
		} else if (gameFolder != null) {
			int hid = p.get("hairId");
			boolean preset = p.get("stdHair") == 1;
			GameFaces.EntryRef href = GameFaces.hairRef(hid, preset);
			if (href != null) {
				try {
					hModel = GameFaces.load(gameFolder, afs2fs, href);
					if (hModel != null) {
						if (info.length() > 0) info.append("  |  ");
						info.append("Hair: ").append(href).append(" (ID ").append(hid).append(preset ? ", preset)" : ", std)");
					}
				} catch (IOException e) {
					errs.append(href).append(": ").append(e.getMessage()).append(' ');
				}
			}
		}

		String emptyMsg = errs.length() > 0 ? "No preview"
				: (p.get("stdFace") == 0 && !preferGdb ? "Edit Mode build face (no preset)" : "Choose a face");
		view.showModels(fModel, hModel, emptyMsg);

		if (errs.length() > 0) {
			note.setText(errs.toString().trim());
		} else if (info.length() > 0) {
			note.setText(info.toString());
		} else {
			note.setText(preferGdb ? "Kitserver GDB face is saved to map.txt on OK."
					: "Select a preset face or change Face/Hair ID (saved in EDIT.bin).");
		}
	}

	private static int clamp(int v, int lo, int hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}

	private static File existing(Gdb g, String rel) {
		File f = g.faceFile(rel.trim());
		return f != null && f.isFile() ? f : null;
	}
}
