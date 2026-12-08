package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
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
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Callname tab of Edit player: edits the player's Callname ID (EDIT.bin offset 112),
 * browses all commentary callnames from dt0f.img (#3003..#3012), plays Pass (slot 0)
 * and Shot attempt (slot 3) CRI ADX clips, and adds/replaces custom callnames via afs2fs.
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
		JButton addBtn = new JButton("Add / Replace callname...");
		addBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addCustomCallname();
			}
		});

		JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		row1.add(new JLabel("Callname ID:"));
		row1.add(idSpinner);
		row1.add(resetBtn);
		row1.add(clearBtn);
		if (gameFolder != null) row1.add(addBtn);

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
			row3.add(new JLabel("Set the game folder (img\\dt0f.img and dt00_*.img) to browse, add and listen to callnames."));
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

		searchField = new JTextField(16);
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
					int adx = sel != null ? sel.firstAdx() : 0;
					if (adx > 0) playAdx(adx);
				}
			}
		});

		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(580, 290));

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
					+ ". Double-click to play Pass clip. Callname ID is saved to EDIT.bin on OK.");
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
				if (e.passAdx() > 0) addPlayButton("Play Pass (ADX " + e.passAdx() + ")", e.passAdx());
				if (e.shotAdx() > 0) addPlayButton("Play Shot attempt (ADX " + e.shotAdx() + ")", e.shotAdx());
				for (int i = 0; i < 6; i++) {
					if (i != 0 && i != 3 && e.slots[i] > 0) {
						addPlayButton("Play #" + (i + 1) + " (ADX " + e.slots[i] + ")", e.slots[i]);
					}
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

	private void addPlayButton(String text, final int adxId) {
		JButton btn = new JButton(text);
		btn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent ev) {
				playAdx(adxId);
			}
		});
		playBtns.add(btn);
	}

	private void addCustomCallname() {
		Callnames.Lang lang = langCombo == null ? null : (Callnames.Lang) langCombo.getSelectedItem();
		if (lang == null || gameFolder == null) return;
		if (afs2fs == null || !afs2fs.available()) {
			JOptionPane.showMessageDialog(this,
					"Kitserver afs2fs must be attached to add custom callnames (Tools > Kitserver).",
					"Add callname", JOptionPane.WARNING_MESSAGE);
			return;
		}

		int defId = p.getCallnameId() > 0 ? p.getCallnameId() : p.getId();
		Callnames.Entry curEntry = catalog != null ? catalog.byId.get(defId) : null;
		String defName = curEntry != null && !curEntry.name.isEmpty() ? curEntry.name : p.getName().toUpperCase();

		JSpinner spId = new JSpinner(new SpinnerNumberModel(Math.max(1, defId), 1, 9999999, 1));
		JTextField nameTf = new JTextField(defName, 24);
		final JTextField passTf = new JTextField(26);
		final JTextField shotTf = new JTextField(26);

		JButton browsePass = browseAudioBtn(passTf, "Choose Pass callname (.wav or .adx)");
		JButton browseShot = browseAudioBtn(shotTf, "Choose Shot attempt callname (.wav or .adx)");

		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;

		c.gridx = 0; c.gridy = 0; form.add(new JLabel("Commentary:"), c);
		c.gridx = 1; c.gridwidth = 2; form.add(new JLabel(lang.toString()), c);
		c.gridwidth = 1;

		c.gridx = 0; c.gridy = 1; form.add(new JLabel("Callname ID:"), c);
		c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; form.add(spId, c);

		c.gridx = 0; c.gridy = 2; c.fill = GridBagConstraints.NONE; form.add(new JLabel("Display name:"), c);
		c.gridx = 1; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL; form.add(nameTf, c);
		c.gridwidth = 1;

		c.gridx = 0; c.gridy = 3; c.fill = GridBagConstraints.NONE; form.add(new JLabel("1. Pass (.wav/.adx):"), c);
		c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1; form.add(passTf, c);
		c.gridx = 2; c.fill = GridBagConstraints.NONE; c.weightx = 0; form.add(browsePass, c);

		c.gridx = 0; c.gridy = 4; form.add(new JLabel("2. Shot attempt (.wav/.adx):"), c);
		c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1; form.add(shotTf, c);
		c.gridx = 2; c.fill = GridBagConstraints.NONE; c.weightx = 0; form.add(browseShot, c);

		c.gridx = 0; c.gridy = 5; c.gridwidth = 3;
		JLabel hint = new JLabel("<html><i>WAV files are automatically converted to CRI ADX (24 kHz mono) and written via afs2fs<br>"
				+ "into " + lang.audioImg + " + dt0f.img #" + lang.dt0fEntry + ". Leave either audio blank to keep/skip it.</i></html>");
		form.add(hint, c);

		int r = JOptionPane.showConfirmDialog(this, form, "Add / Replace custom callname",
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (r != JOptionPane.OK_OPTION) return;

		String pf = passTf.getText().trim(), sf = shotTf.getText().trim();
		if (pf.isEmpty() && sf.isEmpty()) {
			JOptionPane.showMessageDialog(this, "Select at least one audio file (Pass or Shot attempt).",
					"Add callname", JOptionPane.WARNING_MESSAGE);
			return;
		}
		try {
			byte[] passAdx = pf.isEmpty() ? null : AdxAudio.loadOrEncode(new File(pf));
			byte[] shotAdx = sf.isEmpty() ? null : AdxAudio.loadOrEncode(new File(sf));
			int cid = ((Number) spId.getValue()).intValue();
			Callnames.Entry saved = Callnames.saveCustomCallname(gameFolder, afs2fs, lang, cid, nameTf.getText(), passAdx, shotAdx);
			setCallnameId(saved.id);
			loadCatalog();
			JOptionPane.showMessageDialog(this, "Saved callname \"" + saved.name + "\" (ID " + saved.id + ") via afs2fs:\n"
					+ (saved.passAdx() > 0 ? "  Pass: " + lang.audioImg + " #" + saved.passAdx() + "\n" : "")
					+ (saved.shotAdx() > 0 ? "  Shot attempt: " + lang.audioImg + " #" + saved.shotAdx() + "\n" : "")
					+ "  Index: dt0f.img #" + lang.dt0fEntry + "\n\nRemember File > Save to save the player's Callname ID in EDIT.bin.");
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(this, "Could not add callname:\n" + ex.getMessage(),
					"Add callname", JOptionPane.ERROR_MESSAGE);
		}
	}

	private JButton browseAudioBtn(final JTextField target, final String title) {
		JButton b = new JButton("Browse...");
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File start = owner instanceof Editor ? ((Editor) owner).exportFolder() : null;
				JFileChooser fc = new JFileChooser(start);
				fc.setDialogTitle(title);
				fc.setFileFilter(new FileNameExtensionFilter("Audio files (.wav, .adx)", "wav", "adx"));
				if (fc.showOpenDialog(CallnamePanel.this) != JFileChooser.APPROVE_OPTION) return;
				File f = fc.getSelectedFile();
				target.setText(f.getPath());
				if (owner instanceof Editor) ((Editor) owner).setExportFolder(f.getParentFile());
			}
		});
		return b;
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
