package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Transfers tab: two lists side by side (a team, the free agents or all players) and buttons to move players. */
public class TransferPanel extends JPanel {
	private static final String FREE = "<Free agents>", ALL = "<All players>";
	private final JFrame owner;
	private EditFile file;
	private final Side left = new Side(), right = new Side();
	private Runnable onChange;

	private class Side extends JPanel {
		final JComboBox<Object> combo = new JComboBox<Object>();
		final JTextField filter = new JTextField(10);
		final PlayerTableModel model = new PlayerTableModel();
		final JTable table = new JTable(model);
		final JLabel count = new JLabel(" ");

		Side() {
			super(new BorderLayout());
			JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
			combo.setPreferredSize(new Dimension(220, 24));
			combo.setMaximumRowCount(30);
			top.add(combo);
			top.add(new JLabel("Search"));
			top.add(filter);
			add(top, BorderLayout.NORTH);
			table.getColumnModel().getColumn(1).setPreferredWidth(180);
			add(new JScrollPane(table), BorderLayout.CENTER);
			add(count, BorderLayout.SOUTH);
			combo.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					reload();
				}
			});
			filter.getDocument().addDocumentListener(new DocumentListener() {
				public void insertUpdate(DocumentEvent e) {
					reload();
				}

				public void removeUpdate(DocumentEvent e) {
					reload();
				}

				public void changedUpdate(DocumentEvent e) {
					reload();
				}
			});
			table.addMouseListener(new MouseAdapter() {
				public void mouseClicked(MouseEvent e) {
					if (e.getClickCount() == 2) {
						int r = table.getSelectedRow();
						if (r >= 0 && PlayerDialog.edit(owner, model.getPlayer(r))) changed();
					}
				}
			});
		}

		Team team() {
			Object o = combo.getSelectedItem();
			return o instanceof Team ? (Team) o : null;
		}

		void reload() {
			if (file == null) return;
			Team t = team();
			if (t != null) {
				model.showTeam(t, filter.getText());
				count.setText(" " + t.size() + "/32 players");
			} else if (FREE.equals(combo.getSelectedItem())) {
				List<Player> fa = file.freeAgents();
				model.showList(fa, filter.getText());
				count.setText(" " + fa.size() + " free agents");
			} else {
				List<Player> all = file.allPlayers();
				model.showList(all, filter.getText());
				count.setText(" " + all.size() + " players");
			}
		}

		List<Player> selected() {
			List<Player> r = new ArrayList<Player>();
			for (int i : table.getSelectedRows()) r.add(model.getPlayer(i));
			return r;
		}
	}

	public TransferPanel(JFrame owner) {
		super(new BorderLayout());
		this.owner = owner;
		JPanel mid = new JPanel();
		mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
		mid.add(Box.createVerticalGlue());
		mid.add(button("  >>  ", "Move the selected players of the left list to the right team", new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				transfer(left, right);
			}
		}));
		mid.add(button("  <<  ", "Move the selected players of the right list to the left team", new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				transfer(right, left);
			}
		}));
		mid.add(Box.createVerticalStrut(12));
		mid.add(button("Swap", "Swap one selected player on each side (each takes the other's place)", new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				swap();
			}
		}));
		mid.add(Box.createVerticalStrut(12));
		mid.add(button("Release", "Take the selected players out of their team (they become free agents if they have no other team)", new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				release(left);
				release(right);
			}
		}));
		mid.add(Box.createVerticalGlue());
		JPanel lists = new JPanel(new GridLayout(1, 2, 6, 0));
		left.setBorder(BorderFactory.createTitledBorder("First list"));
		right.setBorder(BorderFactory.createTitledBorder("Second list"));
		lists.add(left);
		lists.add(right);
		add(lists, BorderLayout.CENTER);
		add(mid, BorderLayout.EAST);
		JLabel tip = new JLabel(" A player can be in a club and in his national team at the same time. Moving from a club to a club takes him out of the first one.");
		add(tip, BorderLayout.SOUTH);
	}

	private JButton button(String text, String tip, ActionListener a) {
		JButton b = new JButton(text);
		b.setToolTipText(tip);
		b.setAlignmentX(0.5f);
		b.setMaximumSize(new Dimension(90, 28));
		b.addActionListener(a);
		return b;
	}

	public void setOnChange(Runnable r) {
		onChange = r;
	}

	public void setFile(EditFile f) {
		file = f;
		for (Side s : new Side[] { left, right }) {
			s.combo.removeAllItems();
			s.combo.addItem(FREE);
			s.combo.addItem(ALL);
			for (Team t : f.teams) s.combo.addItem(t);
		}
		if (f.teams.size() > 0) left.combo.setSelectedItem(f.teams.get(0));
		right.combo.setSelectedItem(FREE);
		left.reload();
		right.reload();
	}

	public void refresh() {
		left.reload();
		right.reload();
	}

	private void changed() {
		refresh();
		if (onChange != null) onChange.run();
	}

	private static boolean isNational(Team t) {
		return t.id < 300;
	}

	private void transfer(Side from, Side to) {
		Team dest = to.team();
		List<Player> sel = from.selected();
		if (sel.isEmpty()) return;
		if (dest == null) {
			JOptionPane.showMessageDialog(owner, "Choose a team in the other list first (or use Release).");
			return;
		}
		Team src = from.team();
		List<String> full = new ArrayList<String>();
		for (Player p : sel) {
			if (dest.indexOf(p.getId()) >= 0) continue;
			if (dest.size() >= EditFile.SQUAD_MAX) {
				full.add(p.getName());
				continue;
			}
			if (src != null && isNational(src) == isNational(dest)) src.remove(p);
			else if (src == null && !isNational(dest)) {
				// coming from a list: take him out of his current club
				for (Team t : file.teamsOf(p)) {
					if (!isNational(t)) t.remove(p);
				}
			}
			dest.add(p);
		}
		if (!full.isEmpty()) JOptionPane.showMessageDialog(owner, dest.getName() + " already has 32 players. Not moved: " + full);
		changed();
	}

	private void swap() {
		List<Player> a = left.selected(), b = right.selected();
		Team ta = left.team(), tb = right.team();
		if (a.size() != 1 || b.size() != 1 || ta == null || tb == null) {
			JOptionPane.showMessageDialog(owner, "Select one player in a team on each side.");
			return;
		}
		int sa = ta.indexOf(a.get(0).getId()), sb = tb.indexOf(b.get(0).getId());
		if (ta == tb) {
			ta.swapSlots(sa, sb);
		} else {
			if (ta.indexOf(b.get(0).getId()) >= 0 || tb.indexOf(a.get(0).getId()) >= 0) {
				JOptionPane.showMessageDialog(owner, "One of them is already in the other team.");
				return;
			}
			ta.replace(sa, b.get(0));
			tb.replace(sb, a.get(0));
		}
		changed();
	}

	private void release(Side s) {
		Team t = s.team();
		if (t == null) return;
		for (Player p : s.selected()) t.remove(p);
		changed();
	}
}
