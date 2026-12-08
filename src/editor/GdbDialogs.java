package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/** Kitserver GDB windows: a player's face/hair and a team's kits. */
public class GdbDialogs {

	static boolean isHair(String rel) {
		return rel.substring(rel.lastIndexOf('\\') + 1).toLowerCase().contains("hair");
	}

	static JPanel row(String label, JTextField f, JButton b) {
		JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JLabel l = new JLabel(label);
		l.setPreferredSize(new Dimension(70, 20));
		r.add(l);
		r.add(f);
		r.add(b);
		return r;
	}

	static JButton browse(final java.awt.Component d, final Gdb gdb, final JTextField target) {
		JButton b = new JButton("File...");
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				JFileChooser fc = new JFileChooser(gdb.faces());
				fc.setDialogTitle("BIN file (a file from outside the GDB is copied to GDB\\faces\\Imported)");
				if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
				try {
					target.setText(gdb.importFace(fc.getSelectedFile()));
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, ex.getMessage());
				}
			}
		});
		return b;
	}

	static List<String> scan(File faces) {
		List<String> out = new ArrayList<String>();
		scan(faces, "", out);
		return out;
	}

	static void scan(File dir, String prefix, List<String> out) {
		File[] fs = dir.listFiles();
		if (fs == null) return;
		for (File f : fs) {
			if (f.isDirectory()) scan(f, prefix + f.getName() + "\\", out);
			else if (f.getName().toLowerCase().endsWith(".bin")) out.add(prefix + f.getName());
		}
	}

	static String plain(String s) {
		return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
	}

	/** Files whose name shares the most words with the query; with onlyMatches, files with no match are left out. */
	static List<String> rank(List<String> all, String query, final boolean onlyMatches) {
		final String[] words = plain(query).split("[^a-z0-9]+");
		final java.util.Map<String, Integer> score = new java.util.HashMap<String, Integer>();
		List<String> out = new ArrayList<String>();
		for (String s : all) {
			String n = plain(s);
			int sc = 0;
			for (String w : words) {
				if (w.length() >= 3 && n.contains(w)) sc += w.length();
			}
			if (sc > 0 || !onlyMatches) {
				score.put(s, sc);
				out.add(s);
			}
		}
		Collections.sort(out, new Comparator<String>() {
			public int compare(String a, String b) {
				return score.get(b) - score.get(a);
			}
		});
		return out;
	}

	/** "x_face.bin" -> "x_hair.bin", "face.bin" -> "hair.bin" in the same folder, when it exists. */
	static String matchingHair(List<String> all, String face) {
		String h = face.replaceAll("(?i)face", "hair");
		for (String s : all) {
			if (s.equalsIgnoreCase(h)) return s;
		}
		return null;
	}

	// ================================================================ kits
	/** The kit folders of a team in GDB/uni (map.txt by team ID), with kit.png preview and config.txt. */
	/** The kitserver GDB kits of a team, as a panel for the Kits window (d is that window). */
	public static JPanel kitsPanel(final JDialog d, final Gdb gdb, final Team t) {
		final JLabel folderLabel = new JLabel();
		final DefaultListModel<String> kits = new DefaultListModel<String>();
		final JList<String> list = new JList<String>(kits);
		final JLabel preview = new JLabel("", JLabel.CENTER);
		preview.setPreferredSize(new Dimension(520, 270));
		final DefaultTableModel cfg = new DefaultTableModel(new Object[] { "Attribute", "Value" }, 0);
		final JTable cfgTable = new JTable(cfg);
		final File[] dir = new File[1];

		final Runnable reload = new Runnable() {
			public void run() {
				kits.clear();
				try {
					dir[0] = gdb.kitDir(t.id);
				} catch (IOException e) {
					dir[0] = null;
				}
				folderLabel.setText(dir[0] == null ? "  Team ID " + t.id + " has no entry in GDB\\uni\\map.txt (the game uses its own kits)."
						: "  Team ID " + t.id + " -> " + dir[0].getPath() + (dir[0].isDirectory() ? "" : "   (folder missing)"));
				File[] fs = dir[0] == null ? null : dir[0].listFiles();
				if (fs != null) {
					java.util.Arrays.sort(fs);
					for (File f : fs) {
						if (f.isDirectory()) kits.addElement(f.getName());
					}
				}
				if (!kits.isEmpty()) list.setSelectedIndex(0);
				else {
					preview.setIcon(null);
					cfg.setRowCount(0);
				}
			}
		};
		list.addListSelectionListener(new javax.swing.event.ListSelectionListener() {
			public void valueChanged(javax.swing.event.ListSelectionEvent e) {
				String k = list.getSelectedValue();
				cfg.setRowCount(0);
				preview.setIcon(null);
				if (k == null || dir[0] == null) return;
				File kd = new File(dir[0], k);
				try {
					BufferedImage img = ImageIO.read(new File(kd, "kit.png"));
					if (img != null) {
						preview.setIcon(new ImageIcon(img.getScaledInstance(512, 256, Image.SCALE_SMOOTH)));
						preview.setText("");
					} else preview.setText("no kit.png");
				} catch (IOException ex) {
					preview.setText("no kit.png");
				}
				File c = new File(kd, "config.txt");
				if (c.isFile()) {
					try {
						for (String line : new String(Files.readAllBytes(c.toPath()), StandardCharsets.UTF_8).split("\r?\n")) {
							int eq = line.indexOf('=');
							if (line.trim().startsWith("#") || eq < 0) continue;
							cfg.addRow(new Object[] { line.substring(0, eq).trim(), line.substring(eq + 1).trim() });
						}
					} catch (IOException ex) {
						// ignore
					}
				}
			}
		});

		JButton setFolder = new JButton("Kit folder of this team...");
		setFolder.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				JFileChooser fc = new JFileChooser(dir[0] != null && dir[0].isDirectory() ? dir[0] : gdb.uni());
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				fc.setDialogTitle("Team folder inside GDB\\uni (with pa, pb, ga, gb)");
				if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
				try {
					String rel = Gdb.relative(gdb.uni(), fc.getSelectedFile());
					if (rel == null) {
						rel = "Imported\\" + fc.getSelectedFile().getName();
						Gdb.copyDir(fc.getSelectedFile(), new File(gdb.uni(), rel.replace('\\', File.separatorChar)));
					}
					gdb.setKitFolder(t.id, rel);
					reload.run();
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, ex.getMessage());
				}
			}
		});
		JButton importKit = new JButton("Import a kit...");
		importKit.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (dir[0] == null) {
					JOptionPane.showMessageDialog(d, "Choose the kit folder of this team first (it can be a new, empty folder).");
					return;
				}
				JFileChooser fc = new JFileChooser(gdb.uni());
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				fc.setDialogTitle("Folder of one kit (with kit.png and config.txt)");
				if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
				Object as = JOptionPane.showInputDialog(d, "Import as", "Import kit", JOptionPane.QUESTION_MESSAGE, null,
						new String[] { "pa", "pb", "ga", "gb" }, "pa");
				if (as == null) return;
				try {
					Gdb.copyDir(fc.getSelectedFile(), new File(dir[0], as.toString()));
					reload.run();
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, ex.getMessage());
				}
			}
		});
		JButton toggle = new JButton("Disable / enable");
		toggle.setToolTipText("Kitserver only uses folders whose name starts with p or g; disabled kits get an \"off-\" prefix.");
		toggle.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				String k = list.getSelectedValue();
				if (k == null) return;
				String n = k.startsWith("off-") ? k.substring(4) : "off-" + k;
				File to = new File(dir[0], n);
				if (to.exists() || !new File(dir[0], k).renameTo(to)) JOptionPane.showMessageDialog(d, "Could not rename " + k + " to " + n + ".");
				reload.run();
			}
		});
		JButton saveCfg = new JButton("Save config.txt");
		saveCfg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				String k = list.getSelectedValue();
				if (k == null) return;
				if (cfgTable.isEditing()) cfgTable.getCellEditor().stopCellEditing();
				StringBuilder sb = new StringBuilder("# Attribute configuration file (PES Editor 2013 AIo)\r\n\r\n");
				for (int r = 0; r < cfg.getRowCount(); r++) {
					String a = String.valueOf(cfg.getValueAt(r, 0)).trim();
					if (!a.isEmpty()) sb.append(a).append(" = ").append(String.valueOf(cfg.getValueAt(r, 1)).trim()).append("\r\n");
				}
				try {
					File c = new File(new File(dir[0], k), "config.txt");
					Gdb.backup(c);
					Files.write(c.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
					JOptionPane.showMessageDialog(d, "Saved " + c.getPath());
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, ex.getMessage());
				}
			}
		});
		JButton addRow = new JButton("Add attribute");
		addRow.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				cfg.addRow(new Object[] { "", "" });
			}
		});
		JPanel bt = new JPanel(new FlowLayout(FlowLayout.LEFT));
		bt.add(setFolder);
		bt.add(importKit);
		bt.add(toggle);
		bt.add(addRow);
		bt.add(saveCfg);
		JScrollPane ls = new JScrollPane(list);
		ls.setBorder(BorderFactory.createTitledBorder("Kits (pa, pb = players; ga, gb = goalkeepers)"));
		ls.setPreferredSize(new Dimension(200, 300));
		JPanel right = new JPanel(new BorderLayout());
		preview.setBorder(BorderFactory.createTitledBorder("kit.png"));
		right.add(preview, BorderLayout.NORTH);
		JScrollPane cs = new JScrollPane(cfgTable);
		cs.setBorder(BorderFactory.createTitledBorder("config.txt (see the kitserver manual for each attribute)"));
		right.add(cs, BorderLayout.CENTER);
		JPanel out = new JPanel(new BorderLayout());
		out.add(folderLabel, BorderLayout.NORTH);
		out.add(new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, ls, right), BorderLayout.CENTER);
		out.add(bt, BorderLayout.SOUTH);
		reload.run();
		return out;
	}
}
