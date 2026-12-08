package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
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
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

/**
 * Callname tab of Edit player: edits the player's Callname ID (EDIT.bin offset 112),
 * browses all commentary callnames from dt0f.img (#3003..#3012), and plays CRI ADX
 * audio clips directly from dt00_<lang>.img (or afs2fs).
 */
public class CallnamePanel extends JPanel {
	private final JFrame owner;
	private final Player p;
	private File gameFolder;
	private Afs2fs afs2fs;
	private Callnames.Catalog catalog;

	private JSpinner idSpinner;
	private JLabel currentLabel;
	private JPanel playBtns;
	private JComboBox<Callnames.Lang> langCombo;
	private JTextField searchField;
	private DefaultListModel<Callnames.Entry> listModel;
	private JList<Callnames.Entry> list;
	private JLabel statusLabel;
	private boolean updating;

	public CallnamePanel(JFrame owner, Player p) {
		super(new BorderLayout(6, 6));
		this.owner = owner;
		this.p = p;
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		if (owner instanceof Editor) {
			gameFolder = ((Editor) owner).gameFolder(false);
			if (gameFolder != null) afs2fs = new Afs2fs(gameFolder);
		}
		build();
	}

	private void build() {
		removeAll();

		int curId = Math.max(0, p.getCallnameId());
		idSpinner = new JSpinner(new SpinnerNumberModel(curId, 0, 9999999, 1));
		idSpinner.setPreferredSize(new Dimension(110, 24));
		idSpinner.addChangeListener(new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				if (updating) return;
				p.setCallnameId(((Number) idSpinner.getValue()).intValue());
				updateCurrentDisplay();
			}
		});

		JButton resetBtn = new JButton("Use Player ID (" + p.getId() + ")");
		resetBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				setCallnameId(p.getId());
			}
		});
		JButton clearBtn = new JButton("No callname (0)");
		clearBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				setCallnameId(0);
			}
		});

		JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		row1.add(new JLabel("Callname ID:"));
		row1.add(idSpinner);
		row1.add(resetBtn);
		row1.add(clearBtn);

		currentLabel = new JLabel(" ");
		currentLabel.setFont(currentLabel.getFont().deriveFont(Font.BOLD));
		playBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		row2.add(new JLabel("Current:"));
		row2.add(currentLabel);
		row2.add(playBtns);

		JPanel top = new JPanel(new GridLayout(0, 1, 0, 2));
		top.add(row1);
		top.add(row2);

		statusLabel = new JLabel(" ");

		if (gameFolder == null) {
			JButton choose = new JButton("Choose game folder...");
			choose.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					if (!(owner instanceof Editor)) return;
					gameFolder = ((Editor) owner).gameFolder(true);
					if (gameFolder == null) return;
					afs2fs = new Afs2fs(gameFolder);
					build();
					revalidate();
					repaint();
				}
			});
			JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
			row3.add(new JLabel("Set the game folder (img\\dt0f.img and dt00_*.img) to browse and listen to callnames."));
			row3.add(choose);
			top.add(row3);
			add(top, BorderLayout.NORTH);
			updateCurrentDisplay();
			return;
		}

		List<Callnames.Lang> langs = Callnames.installedLangs(gameFolder);
		langCombo = new JComboBox<Callnames.Lang>(langs.toArray(new Callnames.Lang[0]));
		langCombo.setSelectedItem(Callnames.preferredLang(langs));
		langCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				loadCatalog();
			}
		});

		searchField = new JTextField(18);
		searchField.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) { fillList(); }
			public void removeUpdate(DocumentEvent e) { fillList(); }
			public void changedUpdate(DocumentEvent e) { fillList(); }
		});

		JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		row3.add(new JLabel("Commentary:"));
		row3.add(langCombo);
		row3.add(new JLabel("Filter:"));
		row3.add(searchField);
		top.add(row3);

		listModel = new DefaultListModel<Callnames.Entry>();
		list = new JList<Callnames.Entry>(listModel);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				Callnames.Entry sel = list.getSelectedValue();
				if (e.getValueIsAdjusting() || sel == null || updating) return;
				setCallnameId(sel.id);
			}
		});
		list.addMouseListener(new MouseAdapter() {
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) {
					Callnames.Entry sel = list.getSelectedValue();
					if (sel != null && sel.adx.length > 0) playAdx(sel.adx[0]);
				}
			}
		});

		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(560, 290));

		add(top, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		add(statusLabel, BorderLayout.SOUTH);

		loadCatalog();
	}

	private void setCallnameId(int id) {
		updating = true;
		try {
			p.setCallnameId(id);
			idSpinner.setValue(id);
		} finally {
			updating = false;
		}
		updateCurrentDisplay();
	}

	private void loadCatalog() {
		Callnames.Lang lang = langCombo == null ? null : (Callnames.Lang) langCombo.getSelectedItem();
		if (lang == null || gameFolder == null) return;
		try {
			catalog = Callnames.load(gameFolder, afs2fs, lang);
			statusLabel.setText("  " + catalog.entries.size() + " callnames in dt0f.img #" + lang.dt0fEntry
					+ ". Double-click an entry to preview audio. Saved to EDIT.bin on OK.");
		} catch (IOException e) {
			catalog = null;
			statusLabel.setText("  Could not load callnames: " + e.getMessage());
		}
		fillList();
		updateCurrentDisplay();
	}

	private void fillList() {
		if (listModel == null) return;
		listModel.clear();
		if (catalog == null) return;
		String q = searchField == null ? "" : GdbDialogs.plain(searchField.getText().trim());
		int curId = p.getCallnameId();
		int matchIdx = -1;
		for (Callnames.Entry e : catalog.entries) {
			if (!q.isEmpty()) {
				String hay = GdbDialogs.plain(e.name) + " " + e.id;
				if (!hay.contains(q)) continue;
			}
			if (e.id == curId) matchIdx = listModel.size();
			listModel.addElement(e);
		}
		if (matchIdx >= 0) {
			updating = true;
			try {
				list.setSelectedIndex(matchIdx);
				list.ensureIndexIsVisible(matchIdx);
			} finally {
				updating = false;
			}
		}
	}

	private void updateCurrentDisplay() {
		playBtns.removeAll();
		int id = p.getCallnameId();
		if (id == 0) {
			currentLabel.setText("(none)");
		} else if (catalog != null) {
			Callnames.Entry e = catalog.byId.get(id);
			if (e != null) {
				currentLabel.setText(e.name + "  (ID " + e.id + ")");
				for (int i = 0; i < e.adx.length; i++) {
					final int adxId = e.adx[i];
					JButton btn = new JButton("Play #" + (i + 1) + " (ADX " + adxId + ")");
					btn.addActionListener(new ActionListener() {
						public void actionPerformed(ActionEvent ev) {
							playAdx(adxId);
						}
					});
					playBtns.add(btn);
				}
			} else {
				currentLabel.setText("ID " + id + "  (no callname audio in this language)");
			}
		} else {
			currentLabel.setText("ID " + id);
		}
		playBtns.revalidate();
		playBtns.repaint();
	}

	private void playAdx(int adxEntry) {
		if (catalog == null || gameFolder == null) return;
		try {
			byte[] raw = Callnames.readClip(gameFolder, afs2fs, catalog.lang, adxEntry);
			AdxAudio.play(raw);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "Could not play ADX #" + adxEntry + ":\n" + e.getMessage(),
					"Callname audio", JOptionPane.WARNING_MESSAGE);
		}
	}
}
