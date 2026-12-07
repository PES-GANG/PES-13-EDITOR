package editor;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/** Tools > Kitserver: install (copy) it into the game folder, attach/detach with its manager, configure, manual. */
public class KitserverDialog {
	public static void show(final Editor ed) {
		final File game = ed.gameFolder(true);
		if (game == null) return;
		final Kitserver ks = new Kitserver(game);
		final JDialog d = new JDialog(ed, "Kitserver", true);
		final JLabel state = new JLabel();
		final Runnable refresh = new Runnable() {
			public void run() {
				String att = ks.attachedFolder();
				state.setText("<html><body style='width:560px'>Game folder: <tt>" + game.getPath() + "</tt><br>"
						+ "Kitserver folder: " + (ks.installed() ? "<b>installed</b> (<tt>kitserver\\</tt>)" : "<b>not installed</b>") + "<br>"
						+ "pes2013.exe: " + (!ks.exe().isFile() ? "not found" : att == null ? "<b>not attached</b> (the game runs without kitserver)"
								: "<b>attached</b>, loads <tt>" + att + "\\kload.dll</tt>"
										+ (att.equalsIgnoreCase("kitserver") ? "" : " (a patch's own kitserver folder)"))
						+ "</body></html>");
			}
		};
		refresh.run();
		JLabel note = new JLabel("<html><body style='width:560px'><b>What is kitserver.</b> Kitserver 13 (by juce, Robbie and jminhano) is an add-on "
				+ "for PES 2013 (demo, 1.03, 1.04) that changes the game while it runs, without touching its files: <b>afs2fs</b> reads "
				+ "replacement .img content from folders (the editor writes emblems, kits and names this way), <b>kserv</b> and "
				+ "<b>fserv</b> give teams and players kits, faces and hair from the GDB, plus <b>lodmixer</b> (graphics), "
				+ "<b>speeder</b> (game speed) and <b>sides</b> (free side selection).<br><br>"
				+ "<b>Steps:</b> 1) <i>Install</i> copies the unpacked <tt>kitserver</tt> folder into the game folder. "
				+ "2) <i>Attach</i> opens kitserver's manager: click [Attach] there, once (it changes pes2013.exe so the game loads "
				+ "kitserver; [Detach] undoes it). 3) Start the game as usual. If the game is in Program Files, the manager may need "
				+ "to run as administrator.</body></html>");
		JButton install = new JButton("Install / update from folder...");
		install.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				String last = ed.setting("kitserverSource");
				JFileChooser fc = new JFileChooser(last != null ? new File(last) : null);
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				fc.setDialogTitle("Choose the unpacked kitserver folder (the one with manager.exe)");
				if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
				File src = fc.getSelectedFile();
				String err = Kitserver.checkSource(src);
				if (err != null) {
					JOptionPane.showMessageDialog(d, err, "Install kitserver", JOptionPane.ERROR_MESSAGE);
					return;
				}
				ed.setSetting("kitserverSource", src.getPath());
				try {
					List<String> log = ks.install(src);
					refresh.run();
					JTextArea t = new JTextArea(log.isEmpty() ? "Nothing to copy: the game already has these files." : String.join("\n", log), 14, 60);
					t.setEditable(false);
					int r = JOptionPane.showConfirmDialog(d, new Object[] { "Kitserver copied to " + ks.folder().getPath()
							+ "\n(existing config.txt, GDB and other content were kept).", new JScrollPane(t),
							"Open the manager now to attach it to pes2013.exe?" }, "Install kitserver", JOptionPane.YES_NO_OPTION);
					if (r == JOptionPane.YES_OPTION) ks.run("manager.exe");
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Install kitserver", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton manager = button(d, ks, "Attach / detach (manager.exe)", "manager.exe");
		JButton config = button(d, ks, "Settings (config.exe)", "config.exe");
		JButton manual = new JButton("Open manual");
		manual.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					File m = ks.manual();
					if (m == null) throw new java.io.IOException("No manual.html in the kitserver folder.");
					java.awt.Desktop.getDesktop().browse(m.toURI());
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Manual", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton open = new JButton("Open kitserver folder");
		open.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					java.awt.Desktop.getDesktop().open(ks.installed() ? ks.folder() : game);
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Open folder", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton again = new JButton("Check again");
		again.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				refresh.run();
			}
		});
		JButton close = new JButton("Close");
		close.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.dispose();
			}
		});
		JPanel b = new JPanel(new GridLayout(0, 2, 6, 6));
		b.add(install);
		b.add(manager);
		b.add(config);
		b.add(manual);
		b.add(open);
		b.add(again);
		JPanel p = new JPanel(new BorderLayout(8, 8));
		p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		JPanel top = new JPanel(new BorderLayout(6, 10));
		top.add(note, BorderLayout.NORTH);
		top.add(state, BorderLayout.CENTER);
		p.add(top, BorderLayout.NORTH);
		p.add(b, BorderLayout.CENTER);
		JPanel s = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT));
		s.add(close);
		p.add(s, BorderLayout.SOUTH);
		d.setContentPane(p);
		d.pack();
		d.setLocationRelativeTo(ed);
		d.setVisible(true);
	}

	private static JButton button(final JDialog d, final Kitserver ks, String label, final String exe) {
		JButton b = new JButton(label);
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					ks.run(exe);
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Kitserver", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		return b;
	}
}
