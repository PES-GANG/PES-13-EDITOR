package editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Textures inside the game's .img files: browse them as thumbnails (with their internal names),
 * export to PNG and import PNG. Imports are written through kitserver's afs2fs, never into the .img.
 */
public class TextureBrowser extends JFrame {
	private static final int THUMB = 72;

	/** One texture: entry of the .img, item inside the entry. */
	static class Ref {
		int entry, item;
		String name, desc;
		boolean replaced;
		ImageIcon thumb;

		String label() {
			return entry + "." + item + (replaced ? " *" : "");
		}
	}

	private final File game;
	private final Afs2fs afs2fs;
	private final JComboBox<String> imgCombo = new JComboBox<String>();
	private final JTextField filter = new JTextField(14);
	private final JComboBox<String> sizeFilter = new JComboBox<String>(new String[] { "All sizes", "256 colours only", "Square only", "64 px or more" });
	private final DefaultListModel<Ref> model = new DefaultListModel<Ref>();
	private final JList<Ref> grid = new JList<Ref>(model);
	private final List<Ref> all = new ArrayList<Ref>();
	private final Preview preview = new Preview();
	private final JTextArea info = new JTextArea(7, 30);
	private final JLabel status = new JLabel(" ");
	private Afs afs;
	private SwingWorker<Void, Ref> worker;
	private File lastFolder;

	public TextureBrowser(File gameFolder) {
		super("Textures in .img files (PNG export / import) - PES Editor 2013 AIo");
		game = gameFolder;
		afs2fs = new Afs2fs(gameFolder);
		File[] imgs = new File(gameFolder, "img").listFiles();
		if (imgs != null) {
			Arrays.sort(imgs);
			for (File f : imgs) {
				if (f.getName().toLowerCase().endsWith(".img")) imgCombo.addItem(f.getName() + "   (" + f.length() / (1024 * 1024) + " MB)");
			}
		}
		imgCombo.setMaximumRowCount(30);
		JButton open = new JButton("Open");
		open.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				openSelected();
			}
		});
		DocumentListener dl = new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				refilter();
			}

			public void removeUpdate(DocumentEvent e) {
				refilter();
			}

			public void changedUpdate(DocumentEvent e) {
				refilter();
			}
		};
		filter.getDocument().addDocumentListener(dl);
		sizeFilter.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				refilter();
			}
		});
		JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
		top.add(new JLabel(".img"));
		top.add(imgCombo);
		top.add(open);
		top.add(new JLabel("   Name / entry"));
		top.add(filter);
		top.add(sizeFilter);

		grid.setLayoutOrientation(JList.HORIZONTAL_WRAP);
		grid.setVisibleRowCount(-1);
		grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		grid.setFixedCellWidth(THUMB + 26);
		grid.setFixedCellHeight(THUMB + 34);
		grid.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
			public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
				Ref r = (Ref) v;
				JLabel c = (JLabel) super.getListCellRendererComponent(l, "<html><center>" + r.label() + "<br><small>"
						+ esc(shortName(r.name)) + "</small></center></html>", i, s, f);
				c.setIcon(r.thumb);
				c.setVerticalTextPosition(JLabel.BOTTOM);
				c.setHorizontalTextPosition(JLabel.CENTER);
				c.setHorizontalAlignment(JLabel.CENTER);
				c.setToolTipText(r.name + "  " + r.desc);
				return c;
			}
		});
		grid.addListSelectionListener(new javax.swing.event.ListSelectionListener() {
			public void valueChanged(javax.swing.event.ListSelectionEvent e) {
				if (!e.getValueIsAdjusting()) showSelected();
			}
		});

		info.setEditable(false);
		info.setLineWrap(true);
		info.setWrapStyleWord(true);
		JPanel buttons = new JPanel(new GridLayout(0, 1, 2, 2));
		buttons.add(button("Export PNG...", new Runnable() {
			public void run() {
				exportSelected();
			}
		}));
		buttons.add(button("Import PNG...", new Runnable() {
			public void run() {
				importSelected();
			}
		}));
		buttons.add(button("Restore original (remove afs2fs file)", new Runnable() {
			public void run() {
				restoreSelected();
			}
		}));
		buttons.add(button("Export all shown as PNG...", new Runnable() {
			public void run() {
				exportAll();
			}
		}));
		buttons.add(button("Import a folder of exported PNGs...", new Runnable() {
			public void run() {
				importFolder();
			}
		}));
		JPanel right = new JPanel(new BorderLayout());
		preview.setPreferredSize(new Dimension(300, 300));
		preview.setBorder(BorderFactory.createTitledBorder("Preview"));
		right.add(preview, BorderLayout.NORTH);
		right.add(new JScrollPane(info), BorderLayout.CENTER);
		right.add(buttons, BorderLayout.SOUTH);
		right.setPreferredSize(new Dimension(320, 600));

		getContentPane().add(top, BorderLayout.NORTH);
		getContentPane().add(new JScrollPane(grid), BorderLayout.CENTER);
		getContentPane().add(right, BorderLayout.EAST);
		getContentPane().add(status, BorderLayout.SOUTH);
		status.setText(afs2fs.available() ? " Imports go to afs2fs: " + afs2fs.writeRoot().getPath()
				+ "\\img\\<file>.img\\   (the .img files are never changed)"
				: " afs2fs has no img.dir in kitserver\\config.txt: you can export, but imports need afs2fs.");
		setSize(1250, 760);
		setLocationRelativeTo(null);
	}

	private static String esc(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;");
	}

	private static String shortName(String n) {
		return n.length() > 16 ? n.substring(0, 15) + "…" : n;
	}

	private JButton button(String t, final Runnable r) {
		JButton b = new JButton(t);
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				r.run();
			}
		});
		return b;
	}

	public void select(String imgName) {
		for (int i = 0; i < imgCombo.getItemCount(); i++) {
			if (imgCombo.getItemAt(i).startsWith(imgName + " ")) {
				imgCombo.setSelectedIndex(i);
				openSelected();
				return;
			}
		}
	}

	private String imgName() {
		return afs == null ? "" : afs.file.getName();
	}

	private void openSelected() {
		String s = (String) imgCombo.getSelectedItem();
		if (s == null) return;
		File f = new File(new File(game, "img"), s.substring(0, s.indexOf(' ')));
		if (worker != null) worker.cancel(true);
		try {
			afs = new Afs(f);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage());
			return;
		}
		all.clear();
		model.clear();
		worker = new SwingWorker<Void, Ref>() {
			protected Void doInBackground() throws Exception {
				RandomAccessFile r = new RandomAccessFile(afs.file, "r");
				try {
					for (int i = 0; i < afs.count() && !isCancelled(); i++) {
						byte[] data;
						boolean repl = false;
						File ov = afs2fs.override(afs.file.getName(), i);
						if (ov != null) {
							data = java.nio.file.Files.readAllBytes(ov.toPath());
							repl = true;
						} else {
							if (afs.size[i] <= 0) continue;
							data = new byte[afs.size[i]];
							r.seek(afs.offset[i] & 0xFFFFFFFFL);
							r.readFully(data);
						}
						for (Ref ref : refsOf(i, data, repl)) publish(ref);
						if (i % 50 == 0) setProgress(i * 100 / Math.max(1, afs.count()));
					}
				} finally {
					r.close();
				}
				return null;
			}

			protected void process(List<Ref> refs) {
				for (Ref ref : refs) {
					all.add(ref);
					if (accept(ref)) model.addElement(ref);
				}
				status.setText(" " + imgName() + ": " + all.size() + " textures so far...");
			}

			protected void done() {
				status.setText(" " + imgName() + ": " + afs.count() + " entries, " + all.size() + " textures (* = replaced by afs2fs). "
						+ (afs2fs.available() ? "Imports go to " + afs2fs.writeRoot().getPath() : "No afs2fs root: imports disabled."));
			}
		};
		status.setText(" Reading " + f.getName() + "...");
		worker.execute();
	}

	/** Textures of one entry, with thumbnails. */
	private static List<Ref> refsOf(int entry, byte[] raw, boolean replaced) {
		List<Ref> out = new ArrayList<Ref>();
		byte[] d;
		try {
			d = Afs.unpack(raw);
		} catch (IOException e) {
			return out;
		}
		TexContainer c = TexContainer.parse(d);
		if (c == null) return out;
		for (int k = 0; k < c.count(); k++) {
			byte[] it = c.texture(k);
			if (!WeImage.isWe(it)) continue;
			Ref r = new Ref();
			r.entry = entry;
			r.item = k;
			r.name = c.name(k);
			r.desc = WeImage.describe(it);
			r.replaced = replaced;
			BufferedImage im = WeImage.decode(it);
			if (im != null) r.thumb = new ImageIcon(thumb(im));
			out.add(r);
		}
		return out;
	}

	private static BufferedImage thumb(BufferedImage im) {
		double s = Math.min(1.0, Math.min((double) THUMB / im.getWidth(), (double) THUMB / im.getHeight()));
		int w = Math.max(1, (int) (im.getWidth() * s)), h = Math.max(1, (int) (im.getHeight() * s));
		BufferedImage t = new BufferedImage(THUMB, THUMB, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = t.createGraphics();
		checker(g, THUMB, THUMB, 8);
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(im, (THUMB - w) / 2, (THUMB - h) / 2, w, h, null);
		g.dispose();
		return t;
	}

	static void checker(Graphics g, int w, int h, int s) {
		for (int y = 0; y < h; y += s)
			for (int x = 0; x < w; x += s) {
				g.setColor(((x / s + y / s) & 1) == 0 ? new Color(200, 200, 200) : new Color(160, 160, 160));
				g.fillRect(x, y, s, s);
			}
	}

	private boolean accept(Ref r) {
		String f = filter.getText().trim().toLowerCase();
		if (!f.isEmpty() && !r.name.toLowerCase().contains(f) && !String.valueOf(r.entry).equals(f) && !r.label().startsWith(f)) return false;
		int sf = sizeFilter.getSelectedIndex();
		if (sf == 1 && !r.desc.contains("256 colours")) return false;
		String[] wh = r.desc.split(" ")[0].split("x");
		try {
			int w = Integer.parseInt(wh[0]), h = Integer.parseInt(wh[1]);
			if (sf == 2 && w != h) return false;
			if (sf == 3 && (w < 64 || h < 64)) return false;
		} catch (Exception e) {
			// keep
		}
		return true;
	}

	private void refilter() {
		model.clear();
		for (Ref r : all) {
			if (accept(r)) model.addElement(r);
		}
	}

	// ------------------------------------------------------------ data of one entry
	private byte[] currentRaw(int entry) throws IOException {
		File ov = afs2fs.override(imgName(), entry);
		return ov != null ? java.nio.file.Files.readAllBytes(ov.toPath()) : afs.raw(entry);
	}

	private TexContainer container(int entry) throws IOException {
		TexContainer c = TexContainer.parse(Afs.unpack(currentRaw(entry)));
		if (c == null) throw new IOException("Entry " + entry + " is not a texture container.");
		return c;
	}

	private void showSelected() {
		Ref r = grid.getSelectedValue();
		if (r == null) {
			preview.image = null;
			info.setText("");
			preview.repaint();
			return;
		}
		try {
			byte[] it = container(r.entry).texture(r.item);
			preview.image = WeImage.decode(it);
			File ov = afs2fs.override(imgName(), r.entry);
			info.setText(imgName() + "  entry " + r.entry + ", texture " + r.item + "\nName: " + r.name + "\nFormat: " + r.desc
					+ (WeImage.canEncode(it) ? "" : "\n(Import not supported for this format.)")
					+ (ov != null ? "\nReplaced by afs2fs:\n" + ov.getPath() : "\nOriginal from the .img")
					+ (WeImage.isDds(it) ? "\nDDS imports are written as 32-bit DDS (bigger file, no quality loss)." : ""));
		} catch (IOException e) {
			info.setText(e.getMessage());
		}
		preview.repaint();
	}

	private String fileBase(Ref r) {
		String n = r.name.replaceAll("\\.tex$", "").replaceAll("[^A-Za-z0-9_-]", "_");
		return imgName().replace(".img", "") + "_" + r.entry + "_" + r.item + (n.isEmpty() ? "" : "_" + n);
	}

	private void writePng(byte[] it, File f) throws IOException {
		BufferedImage im = WeImage.indexed(it);
		if (im == null) im = WeImage.decode(it);
		if (im == null) throw new IOException("This texture format cannot be read.");
		ImageIO.write(im, "png", f);
	}

	private void exportSelected() {
		Ref r = grid.getSelectedValue();
		if (r == null) return;
		JFileChooser fc = new JFileChooser(lastFolder);
		fc.setSelectedFile(new File(fc.getCurrentDirectory(), fileBase(r) + ".png"));
		if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
		lastFolder = fc.getSelectedFile().getParentFile();
		try {
			writePng(container(r.entry).texture(r.item), fc.getSelectedFile());
			status.setText(" Exported " + fc.getSelectedFile().getPath());
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage());
		}
	}

	private void exportAll() {
		if (model.isEmpty()) return;
		JFileChooser fc = new JFileChooser(lastFolder);
		fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		fc.setDialogTitle("Folder for " + model.size() + " PNG files");
		if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
		File dir = fc.getSelectedFile();
		lastFolder = dir;
		int ok = 0;
		Map<Integer, TexContainer> cache = new LinkedHashMap<Integer, TexContainer>();
		for (int i = 0; i < model.size(); i++) {
			Ref r = model.get(i);
			try {
				TexContainer c = cache.get(r.entry);
				if (c == null) {
					c = container(r.entry);
					cache.clear();
					cache.put(r.entry, c);
				}
				writePng(c.texture(r.item), new File(dir, fileBase(r) + ".png"));
				ok++;
			} catch (IOException e) {
				// skip formats that cannot be read
			}
		}
		JOptionPane.showMessageDialog(this, ok + " PNG files written to " + dir.getPath()
				+ "\nThe names (<img>_<entry>_<texture>_...) let \"Import a folder\" put them back in place.");
	}

	private boolean checkAfs2fs() {
		if (afs2fs.available()) return true;
		JOptionPane.showMessageDialog(this, "Imports are written through kitserver's afs2fs, and kitserver\\config.txt has no\n"
				+ "[afs2fs] img.dir. Add for example:\n\n[afs2fs]\nimg.dir = \"example-root\"\n\nand open this window again.");
		return false;
	}

	private BufferedImage readPng(File f) throws IOException {
		BufferedImage im = ImageIO.read(f);
		if (im == null) throw new IOException(f.getName() + " is not an image file.");
		return im;
	}

	private void importSelected() {
		Ref r = grid.getSelectedValue();
		if (r == null || !checkAfs2fs()) return;
		JFileChooser fc = new JFileChooser(lastFolder);
		fc.setFileFilter(new FileNameExtensionFilter("PNG images", "png"));
		if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
		lastFolder = fc.getSelectedFile().getParentFile();
		try {
			TexContainer c = container(r.entry);
			byte[] it = c.texture(r.item);
			if (!WeImage.canEncode(it)) throw new IOException("Import is not supported for this format (" + r.desc + ").");
			BufferedImage im = readPng(fc.getSelectedFile());
			String note = im.getWidth() != WeImage.width(it) || im.getHeight() != WeImage.height(it)
					? "\nThe PNG is " + im.getWidth() + "x" + im.getHeight() + "; it was scaled to " + WeImage.width(it) + "x" + WeImage.height(it) + "."
					: "";
			c.setTexture(r.item, WeImage.encodeLike(it, im));
			File out = afs2fs.write(imgName(), r.entry, prefix(r), Afs.repackLike(currentRaw(r.entry), c.data));
			reloadEntry(r.entry);
			JOptionPane.showMessageDialog(this, "Imported into " + out.getPath() + note);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "Could not import:\n" + e.getMessage());
		}
	}

	private static String prefix(Ref r) {
		String n = r.name.replaceAll("\\.tex$", "").replaceAll("_?\\d+$", "");
		return n.isEmpty() ? "tex" : n;
	}

	private static final Pattern EXPORTED = Pattern.compile("^(.+?)_(\\d+)_(\\d+)(_.*)?\\.png$", Pattern.CASE_INSENSITIVE);

	private void importFolder() {
		if (afs == null || !checkAfs2fs()) return;
		JFileChooser fc = new JFileChooser(lastFolder);
		fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		fc.setDialogTitle("Folder with PNGs named <img>_<entry>_<texture>_....png");
		if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
		lastFolder = fc.getSelectedFile();
		String base = imgName().replace(".img", "");
		Map<Integer, Map<Integer, File>> byEntry = new LinkedHashMap<Integer, Map<Integer, File>>();
		File[] fs = fc.getSelectedFile().listFiles();
		if (fs != null) {
			Arrays.sort(fs);
			for (File f : fs) {
				Matcher m = EXPORTED.matcher(f.getName());
				if (!m.matches() || !m.group(1).equalsIgnoreCase(base)) continue;
				int e = Integer.parseInt(m.group(2)), k = Integer.parseInt(m.group(3));
				if (e >= afs.count()) continue;
				if (!byEntry.containsKey(e)) byEntry.put(e, new LinkedHashMap<Integer, File>());
				byEntry.get(e).put(k, f);
			}
		}
		if (byEntry.isEmpty()) {
			JOptionPane.showMessageDialog(this, "No PNG named " + base + "_<entry>_<texture>....png in that folder.");
			return;
		}
		int n = 0;
		for (Map<Integer, File> v : byEntry.values()) n += v.size();
		if (JOptionPane.showConfirmDialog(this, "Import " + n + " PNG files into " + byEntry.size() + " entries of " + imgName()
				+ " (through afs2fs)?\nPNGs that did not change are imported too.", "Import folder", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
		int ok = 0;
		StringBuilder errors = new StringBuilder();
		for (Map.Entry<Integer, Map<Integer, File>> en : byEntry.entrySet()) {
			try {
				TexContainer c = container(en.getKey());
				String pre = "tex";
				for (Map.Entry<Integer, File> it : en.getValue().entrySet()) {
					int k = it.getKey();
					if (k >= c.count()) continue;
					byte[] orig = c.texture(k);
					if (!WeImage.canEncode(orig)) continue;
					c.setTexture(k, WeImage.encodeLike(orig, readPng(it.getValue())));
					Ref fake = new Ref();
					fake.name = c.name(k);
					pre = prefix(fake);
					ok++;
				}
				afs2fs.write(imgName(), en.getKey(), pre, Afs.repackLike(currentRaw(en.getKey()), c.data));
				reloadEntry(en.getKey());
			} catch (IOException e) {
				errors.append("\nentry ").append(en.getKey()).append(": ").append(e.getMessage());
			}
		}
		JOptionPane.showMessageDialog(this, ok + " textures imported." + errors);
	}

	private void restoreSelected() {
		Ref r = grid.getSelectedValue();
		if (r == null) return;
		try {
			File f = afs2fs.override(imgName(), r.entry);
			if (f == null) {
				JOptionPane.showMessageDialog(this, "Entry " + r.entry + " is not replaced: the game uses the original.");
				return;
			}
			if (JOptionPane.showConfirmDialog(this, "Remove " + f.getPath() + "?\nThe game goes back to the original of entry " + r.entry
					+ " (a .bak copy of the file is kept).", "Restore original", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
			afs2fs.remove(imgName(), r.entry);
			reloadEntry(r.entry);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage());
		}
	}

	/** Re-reads one entry after an import or restore and updates its thumbnails. */
	private void reloadEntry(int entry) throws IOException {
		File ov = afs2fs.override(imgName(), entry);
		List<Ref> fresh = refsOf(entry, currentRaw(entry), ov != null);
		int sel = grid.getSelectedIndex();
		for (Ref nr : fresh) {
			for (int i = 0; i < all.size(); i++) {
				Ref o = all.get(i);
				if (o.entry == nr.entry && o.item == nr.item) all.set(i, nr);
			}
		}
		refilter();
		if (sel >= 0 && sel < model.size()) grid.setSelectedIndex(sel);
		showSelected();
	}

	private static class Preview extends JComponent {
		BufferedImage image;

		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0;
			java.awt.Insets in = getInsets();
			int w = getWidth() - in.left - in.right, h = getHeight() - in.top - in.bottom;
			g.translate(in.left, in.top);
			checker(g, w, h, 10);
			if (image == null) return;
			double s = Math.min((double) w / image.getWidth(), (double) h / image.getHeight());
			if (s > 1) s = Math.floor(s);
			int dw = (int) (image.getWidth() * s), dh = (int) (image.getHeight() * s);
			g.drawImage(image, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
			g.setColor(Color.DARK_GRAY);
			g.drawString(image.getWidth() + " x " + image.getHeight(), 4, h - 4);
		}
	}

	public static void open(JFrame owner, File gameFolder) {
		if (gameFolder == null || !new File(gameFolder, "img").isDirectory()) {
			JOptionPane.showMessageDialog(owner, "The game folder has no img folder. Choose it in Tools > Game folder.");
			return;
		}
		final TextureBrowser b = new TextureBrowser(gameFolder);
		b.setVisible(true);
		SwingUtilities.invokeLater(new Runnable() {
			public void run() {
				b.select("dt04.img");
			}
		});
	}
}
