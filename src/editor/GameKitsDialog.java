package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Kits (game): the team's own kit textures from dt0c.img, with PNG export/import through afs2fs. */
public class GameKitsDialog {
	private static final int W = 384, H = 192;

	/** Kits window: one window, two tabs (the game's own kits and the kitserver GDB kits), each explained. */
	public static void show(final Editor ed, final Team team) {
		final File game = ed.gameFolder(true);
		if (game == null) return;
		final JDialog d = new JDialog(ed, "Kits - " + team.getName(), true);
		javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
		tabs.addTab("Game kits (dt0c.img)", gamePanel(d, ed, game, team));
		Gdb gdb = ed.gdb(false);
		JPanel g = new JPanel(new BorderLayout(6, 6));
		g.add(note("<b>Kitserver kits (GDB).</b> GDB is kitserver's <i>graphics database</i>: the folder <tt>GDB\\uni</tt> next to the game. "
				+ "<tt>map.txt</tt> links a team ID to a kit folder, and each kit (pa, pb = players; ga, gb = goalkeepers) is a "
				+ "<tt>kit.png</tt> plus a <tt>config.txt</tt> (name, numbers, colours, model). While the game runs, kitserver puts "
				+ "these kits in place of the game kits; the .img files and the EDIT.bin are not changed. A team with a GDB kit "
				+ "shows the GDB kit in the game, not the one in the first tab."), BorderLayout.NORTH);
		if (gdb != null) g.add(GdbDialogs.kitsPanel(d, gdb, team), BorderLayout.CENTER);
		else g.add(new JLabel("No kitserver GDB folder found in the game folder (Tools > Game folder).", JLabel.CENTER), BorderLayout.CENTER);
		tabs.addTab("Kitserver kits (GDB)", g);
		try {
			if (gdb != null && gdb.kitDir(team.id) != null) tabs.setSelectedIndex(1);
		} catch (Exception e) {
			// stay on the game kits
		}
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		p.add(tabs, BorderLayout.CENTER);
		JButton close = new JButton("Close");
		close.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.dispose();
			}
		});
		JPanel s = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT));
		s.add(close);
		p.add(s, BorderLayout.SOUTH);
		d.setContentPane(p);
		d.setSize(1240, 600);
		d.setLocationRelativeTo(ed);
		d.setVisible(true);
	}

	private static JLabel note(String html) {
		JLabel l = new JLabel("<html><body style='width:900px'>" + html + "</body></html>");
		l.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 4));
		return l;
	}

	private static JPanel gamePanel(JDialog d, Editor ed, File game, Team team) {
		GameKits gk = new GameKits(game);
		int editBase = team.getKitTextureBase();
		int base = gk.baseOf(team);
		String state;
		if (!team.hasKits() || base == 0xFFFF || base < 0) state = "This team has no licensed kit (texture base FFFF): the game draws a generic kit with the team colours.";
		else if (!GameKits.hasKit(base)) state = "Texture base " + base + ": dt0c.img only has kits for bases 0-255; this team's kit is somewhere else (not found yet).";
		else state = (base != editBase ? "EDIT.bin texture base " + editBase + " (256 or more): the game takes base " + base + " from its database (dt04.img entry 35). " : "Texture base " + base + ": ")
				+ "dt0c.img entry " + GameKits.entryOf(base, GameKits.GK) + " (goalkeeper) and "
				+ GameKits.entryOf(base, GameKits.HOME) + " (home, away)." + (gk.canWrite() ? "" : " Kitserver is not attached: importing writes straight into the .img (with backup).");
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(note("<b>Game kits.</b> The kits the game itself has, stored as textures in <tt>img\\dt0c.img</tt>. The EDIT.bin says which "
				+ "ones each team uses (its texture base). Import PNG never rewrites the .img: it writes an afs2fs file in the kitserver "
				+ "folder (with a backup), and Restore takes it away.<br>" + state), BorderLayout.NORTH);
		JPanel grid = new JPanel(new GridLayout(1, 3, 8, 8));
		for (int k : new int[] { GameKits.HOME, GameKits.AWAY, GameKits.GK }) grid.add(kitBox(d, ed, gk, base, k, team));
		JPanel top = new JPanel(new BorderLayout());
		top.add(grid, BorderLayout.NORTH);
		p.add(top, BorderLayout.CENTER);
		return p;
	}

	private static JPanel kitBox(final JDialog d, final Editor ed, final GameKits gk, final int base, final int kind, final Team team) {
		final JPanel p = new JPanel(new BorderLayout(4, 4));
		p.setBorder(BorderFactory.createTitledBorder(GameKits.KIND[kind]));
		final JLabel pic = new JLabel("", JLabel.CENTER);
		pic.setPreferredSize(new Dimension(W, H));
		final JLabel info = new JLabel(" ");
		info.setFont(info.getFont().deriveFont(10f));
		final Runnable refresh = new Runnable() {
			public void run() {
				try {
					BufferedImage im = gk.image(base, kind);
					pic.setIcon(im == null ? null : new ImageIcon(WeImage.scaled(im, W, H)));
					pic.setText(im == null ? "No game kit" : "");
					File ov = GameKits.hasKit(base) ? gk.override(base, kind) : null;
					info.setText(!GameKits.hasKit(base) ? " " : ov != null ? "afs2fs: " + ov.getName() : "dt0c.img entry " + GameKits.entryOf(base, kind));
				} catch (Exception e) {
					pic.setIcon(null);
					pic.setText(e.getMessage());
				}
			}
		};
		refresh.run();
		JPanel b = new JPanel(new GridLayout(1, 3, 4, 4));
		JButton ex = new JButton("Export PNG...");
		ex.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, ed, true, team.getName() + " " + GameKits.KIND[kind].toLowerCase() + " kit");
				if (f == null) return;
				try {
					javax.imageio.ImageIO.write(gk.exportImage(base, kind), "png", f);
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Export", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton im = new JButton("Import PNG...");
		im.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, ed, false, "");
				if (f == null) return;
				try {
					BufferedImage src = javax.imageio.ImageIO.read(f);
					if (src == null) throw new java.io.IOException("Not an image: " + f.getName());
					boolean ks = gk.canWrite();
					File w = ks ? gk.set(base, kind, src) : gk.setDirect(base, kind, src);
					refresh.run();
					JOptionPane.showMessageDialog(d, "Written to " + w.getPath() + (ks
							? "\n(the game reads it through afs2fs; a backup of a replaced file is in editor-backups)."
							: "\n(written inside the .img; the original entry is in editor-img-backups)."));
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Import", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton rs = new JButton("Restore");
		rs.setToolTipText("Puts back the kit the game had before the editor changed it");
		rs.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					if (gk.canWrite()) gk.restore(base, kind);
					else gk.restoreDirect(base, kind);
					refresh.run();
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Restore", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		boolean has = GameKits.hasKit(base);
		ex.setEnabled(has);
		im.setEnabled(has);
		rs.setEnabled(has);
		b.add(ex);
		b.add(im);
		b.add(rs);
		p.add(pic, BorderLayout.CENTER);
		JPanel s = new JPanel(new BorderLayout());
		s.add(b, BorderLayout.NORTH);
		s.add(info, BorderLayout.SOUTH);
		p.add(s, BorderLayout.SOUTH);
		return p;
	}

	private static File choose(JDialog d, Editor ed, boolean save, String name) {
		JFileChooser fc = new JFileChooser(ed.exportFolder());
		fc.setFileFilter(new FileNameExtensionFilter("png files", "png"));
		if (save) fc.setSelectedFile(new File(fc.getCurrentDirectory(), name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".png"));
		int r = save ? fc.showSaveDialog(d) : fc.showOpenDialog(d);
		if (r != JFileChooser.APPROVE_OPTION) return null;
		File f = fc.getSelectedFile();
		if (save && !f.getName().toLowerCase().endsWith(".png")) f = new File(f.getPath() + ".png");
		ed.setExportFolder(f.getParentFile());
		return f;
	}
}
