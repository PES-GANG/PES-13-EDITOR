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
		final SpecialTeams st;
		try {
			st = new SpecialTeams(game);
		} catch (Exception e) {
			JOptionPane.showMessageDialog(ed, e.getMessage(), "Copa Libertadores teams", JOptionPane.ERROR_MESSAGE);
			return;
		}
		final JDialog d = new JDialog(ed, "Copa Libertadores teams (dt04.img)", true);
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
				where.setText(ov > 0 ? ov + " of 5 Libertadores dt04.img entries overridden in afs2fs"
						: "Reading original img\\dt04.img entries 36, 38, 39, 40, 43");
			}
		};
		showWhere.run();
		JLabel note = new JLabel("<html><body style='width:620px'><b>Copa Libertadores teams (dt04.img).</b> The 38 licensed Copa Libertadores teams "
				+ "(and Arsenal) are stored apart from EDIT.bin in <tt>img\\dt04.img</tt> (players in #36, tactics in #38, names in #39, "
				+ "squads in #40, team list in #42, kits in #43). When the game folder is set, the editor now loads them directly in the "
				+ "<b>Teams</b> and <b>Transfers</b> tabs (under <i>Copa Libertadores</i>) so you can edit names, squads, players, kits, "
				+ "emblems and tactics freely and save with <b>File &gt; Save</b> (via kitserver afs2fs, never modifying the .img). "
				+ "Use <b>Restore all</b> here to revert all Libertadores afs2fs overrides back to the original dt04.img.</body></html>");
		note.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 4));
		JButton save = new JButton("Save names");
		save.setEnabled(st.canWrite());
		if (!st.canWrite()) save.setToolTipText("Needs kitserver (afs2fs) in the game folder");
		save.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					File f = st.save();
					showWhere.run();
					JOptionPane.showMessageDialog(d, "Written to " + f.getPath());
				} catch (Exception x) {
					JOptionPane.showMessageDialog(d, x.getMessage(), "Save", JOptionPane.ERROR_MESSAGE);
				}
			}
		});
		JButton restore = new JButton("Restore all");
		restore.setEnabled(st.canWrite());
		restore.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				try {
					java.util.List<File> fs = st.restoreAll();
					JOptionPane.showMessageDialog(d, fs.isEmpty() ? "No Libertadores afs2fs overrides to restore."
							: "Restored " + fs.size() + " dt04.img override(s).");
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
