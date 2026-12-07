package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;

/** Tools > Copa Libertadores teams: the teams the game keeps in dt04.img (not in the EDIT.bin), names editable. */
public class SpecialTeamsDialog {
	public static void show(final Editor ed) {
		File game = ed.gameFolder(true);
		if (game == null) return;
		java.util.List<SpecialTeams> all = SpecialTeams.loadAll(game, null);
		if (all.isEmpty()) {
			JOptionPane.showMessageDialog(ed, "No Copa Libertadores database found in dt04.img or DLC 6.0 dt0f.img.",
					"Copa Libertadores teams", JOptionPane.ERROR_MESSAGE);
			return;
		}
		final SpecialTeams st;
		if (all.size() == 1) {
			st = all.get(0);
		} else {
			Object pick = JOptionPane.showInputDialog(ed,
					"Data Pack 6.0 detected (both Libertadores 2012 and 2013 are installed).\nChoose which database to inspect or restore:",
					"Copa Libertadores teams", JOptionPane.QUESTION_MESSAGE, null, all.toArray(), all.get(1));
			if (!(pick instanceof SpecialTeams)) return;
			st = (SpecialTeams) pick;
		}
		final JDialog d = new JDialog(ed, st.label + " (" + st.imgName + ")", true);
		final AbstractTableModel model = new AbstractTableModel() {
			final String[] cols = { "ID", "Name", "Short", "Name (Japanese)" };

			public int getRowCount() {
				return st.count();
			}

			public int getColumnCount() {
				return cols.length;
			}

			public String getColumnName(int c) {
				return cols[c];
			}

			public boolean isCellEditable(int r, int c) {
				return c == 1 || c == 2;
			}

			public Object getValueAt(int r, int c) {
				switch (c) {
				case 0:
					return st.ids.get(r);
				case 1:
					return st.name(r, 0);
				case 2:
					return st.shortName(r);
				default:
					return st.name(r, 5);
				}
			}

			public void setValueAt(Object v, int r, int c) {
				String s = String.valueOf(v).trim();
				if (s.isEmpty()) return;
				if (c == 1) st.setName(r, s);
				else if (c == 2) st.setShortName(r, s);
				fireTableRowsUpdated(r, r);
			}
		};
		JTable t = new JTable(model);
		t.getColumnModel().getColumn(0).setMaxWidth(60);
		t.getColumnModel().getColumn(2).setMaxWidth(70);
		final JLabel where = new JLabel();
		final Runnable showWhere = new Runnable() {
			public void run() {
				int ov = st.overrideCount();
				int dir = st.directBackupCount();
				if (ov > 0 && dir > 0) where.setText(ov + " afs2fs override(s) + " + dir + " direct dt04.img edit(s)");
				else if (ov > 0) where.setText(ov + " of 5 Libertadores entries overridden in Kitserver (afs2fs)");
				else if (dir > 0) where.setText(dir + " of 5 Libertadores entries modified directly in dt04.img (backed up)");
				else where.setText("Reading original img\\dt04.img entries 36, 38, 39, 40, 43");
			}
		};
		showWhere.run();
		JLabel note = new JLabel("<html><body style='width:640px'><b>Copa Libertadores teams (dt04.img).</b> The 38 licensed Copa Libertadores teams "
				+ "(and Arsenal) are not in EDIT.bin — the game reads them from <tt>img\\dt04.img</tt> (players #36, tactics #38, names #39, "
				+ "squads #40, list #42, kits #43). When the game folder is set, they appear directly in the <b>Teams</b> and <b>Transfers</b> "
				+ "tabs under <i>Copa Libertadores</i>.<br><br>"
				+ "<b>Two ways to save changes (chosen on File &gt; Save):</b><br>"
				+ "&bull; <b>Kitserver (afs2fs) — Recommended:</b> leaves <tt>dt04.img</tt> untouched and writes loose override files "
				+ "(Kitserver is bundled in <i>Tools &gt; Kitserver</i>).<br>"
				+ "&bull; <b>Direct to dt04.img (No Kitserver):</b> replaces only the modified entries inside <tt>img\\dt04.img</tt> "
				+ "with automatic backups in <tt>editor-img-backups\\dt04.img\\</tt>.<br>"
				+ "<b>Restore all</b> reverts both afs2fs overrides and direct <tt>dt04.img</tt> edits back to the original files.</body></html>");
		note.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 4));
		JButton save = new JButton("Save names (afs2fs)");
		save.setEnabled(st.canWrite());
		if (!st.canWrite()) save.setToolTipText("Needs Kitserver (afs2fs) — install via Tools > Kitserver, or use Save directly to dt04.img");
		save.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					File f = st.save();
					showWhere.run();
					JOptionPane.showMessageDialog(d, "Written via afs2fs to:\n" + f.getPath());
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Save", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton saveDirect = new JButton("Save directly to dt04.img");
		saveDirect.setEnabled(st.canWriteDirect());
		saveDirect.setToolTipText("Writes modified names directly into img\\dt04.img (no Kitserver needed; automatic backup made first)");
		saveDirect.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!st.isModified()) {
					JOptionPane.showMessageDialog(d, "No name changes to save.");
					return;
				}
				if (JOptionPane.showConfirmDialog(d, "Write name changes directly into img\\dt04.img?\n"
						+ "An automatic backup will be saved in editor-img-backups\\dt04.img\\ so Restore all can revert it.",
						"Save directly to dt04.img", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
				try {
					st.saveDirectToImg();
					showWhere.run();
					JOptionPane.showMessageDialog(d, "Saved directly into img\\dt04.img (backup in editor-img-backups\\dt04.img\\).");
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Save", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton restore = new JButton("Restore all");
		restore.setEnabled(st.canWrite() || st.directBackupCount() > 0);
		restore.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					java.util.List<File> fs = st.restoreAll();
					JOptionPane.showMessageDialog(d, fs.isEmpty() ? "No Libertadores overrides or dt04.img backups to restore."
							: "Restored " + fs.size() + " entry/entries back to the original dt04.img.");
					d.dispose();
					show(ed);
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Restore", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton close = new JButton("Close");
		close.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (st.isModified() && JOptionPane.showConfirmDialog(d, "Names changed but not saved. Close anyway?", "Close",
						JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
				d.dispose();
			}
		});
		JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		b.add(save);
		b.add(saveDirect);
		b.add(restore);
		b.add(close);
		JPanel s = new JPanel(new BorderLayout());
		s.add(where, BorderLayout.WEST);
		s.add(b, BorderLayout.EAST);
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		p.add(note, BorderLayout.NORTH);
		p.add(new JScrollPane(t), BorderLayout.CENTER);
		p.add(s, BorderLayout.SOUTH);
		d.setContentPane(p);
		d.setSize(760, 640);
		d.setLocationRelativeTo(ed);
		d.setVisible(true);
	}
}
