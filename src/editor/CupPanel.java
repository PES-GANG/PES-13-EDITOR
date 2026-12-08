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

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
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

/** Cups tab: domestic cups, continental/international cups, and club tournaments (EDIT.bin name/ball + dt04.img logo PNG). */
public class CupPanel extends JPanel {
	private final JFrame owner;
	private EditFile file;
	private LeagueData data;
	private LeagueData.Entry current;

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
		settings.setBorder(BorderFactory.createTitledBorder("Cup (EDIT.bin)"));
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
		logoPreview.setPreferredSize(new Dimension(192, 192));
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

		JPanel right = new JPanel(new BorderLayout(8, 8));
		right.add(settings, BorderLayout.NORTH);
		JPanel logoWrap = new JPanel(new FlowLayout(FlowLayout.LEFT));
		logoWrap.add(logoBox);
		right.add(logoWrap, BorderLayout.CENTER);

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
		list.repaint();
		if (list.getSelectedIndex() < 0 && listModel.size() > 0) list.setSelectedIndex(0);
		else showEntry(list.getSelectedValue());
	}

	public void refresh() {
		list.repaint();
		showEntry(current != null ? current : list.getSelectedValue());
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
			return;
		}
		boolean editable = e.editIndex >= 0;
		nameField.setEnabled(editable);
		ballSpinner.setEnabled(editable);
		applyBtn.setEnabled(editable);
		resetNameBtn.setEnabled(editable);
		if (editable) {
			String edited = data.getEditedName(e);
			nameField.setText(edited.isEmpty() ? e.defaultName : edited);
			ballSpinner.setValue(data.getBallId(e));
			compInfo.setText(edited.isEmpty()
					? "  Using default game name (" + e.defaultName + "). Edit and click Apply (saved with File > Save)."
					: "  Edited in EDIT.bin (slot " + e.editIndex + ", default: " + e.defaultName + ").");
		} else {
			nameField.setText(e.defaultName);
			ballSpinner.setValue(0);
			compInfo.setText("  Name is fixed in the game (not stored in EDIT.bin); logo can still be replaced via afs2fs.");
		}
		showLogo(e);
	}

	private void showLogo(LeagueData.Entry e) {
		logoPreview.setIcon(null);
		if (e.logoEntry < 0) {
			logoPreview.setIcon(icon(null, 192));
			logoInfo.setText("No logo in dt04.img.");
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
			return;
		}
		File game = ed().gameFolder(false);
		if (game == null) {
			logoPreview.setIcon(icon(null, 192));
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
			logoPreview.setIcon(icon(im, 192));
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
			logoPreview.setIcon(icon(null, 192));
			logoInfo.setText("Error: " + ex.getMessage());
			exportLogoBtn.setEnabled(false);
			importLogoBtn.setEnabled(false);
			restoreLogoBtn.setEnabled(false);
		}
	}

	private void applyCup() {
		if (current == null || data == null || current.editIndex < 0) return;
		String newName = nameField.getText().trim();
		data.setName(current, newName);
		data.setBallId(current, ((Number) ballSpinner.getValue()).intValue());
		String menuNote = syncMenuTexts(newName);
		list.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		ed().changed();
	}

	private void resetName() {
		if (current == null || data == null || current.editIndex < 0) return;
		data.setName(current, "");
		String menuNote = syncMenuTexts("");
		list.repaint();
		showEntry(current);
		if (menuNote != null) compInfo.setText(menuNote);
		ed().changed();
	}

	private String syncMenuTexts(String newName) {
		if (!LeagueText.supported(current)) return null;
		File game = ed().gameFolder(false);
		if (game == null) return null;
		try {
			int n = LeagueText.applyName(game, current, newName);
			if (n > 0) {
				return "  Updated EDIT.bin and " + n + " in-game menu text file(s) (dt05/dt06 via afs2fs). Remember File > Save.";
			}
			if (n < 0) {
				return "  Updated EDIT.bin only (attach Kitserver afs2fs so fixed menu names also update in-game).";
			}
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(owner, "EDIT.bin updated, but could not update in-game menu texts (dt05/dt06):\n" + ex.getMessage(),
					"Menu texts", JOptionPane.WARNING_MESSAGE);
		}
		return null;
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
