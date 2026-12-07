package editor;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.table.AbstractTableModel;

/** Squad and tactics window: formation on a pitch (drag players), positions, runs, set pieces and sliders. */
public class TacticsDialog extends JDialog {
	private final JFrame owner;
	private final Team team;
	private final Tactics tac;
	private final Pitch pitch = new Pitch();
	private final StartersModel startersModel = new StartersModel();
	private final JTable starters = new JTable(startersModel);
	private final PlayerTableModel benchModel = new PlayerTableModel();
	private final JTable bench = new JTable(benchModel);
	private final JCheckBox[] arrowBoxes = new JCheckBox[8];
	private final JComboBox<String> posCombo = new JComboBox<String>(PlayerFields.POSITIONS);
	private final JComboBox<String> emphCombo = new JComboBox<String>(Tactics.EMPHASIS_NAMES);
	private final JComboBox<String> markCombo = new JComboBox<String>();
	@SuppressWarnings("unchecked")
	private final JComboBox<String>[] pieces = new JComboBox[7];
	private final JSlider[] sliders = new JSlider[7];
	private final JLabel shape = new JLabel();
	private final JComboBox<String> copyCombo = new JComboBox<String>(new String[] { "Copy 1 (in use)", "Copy 2", "Copy 3", "Copy 4" });
	private int sel = -1;
	private boolean loading;
	private boolean changed;

	public static boolean show(JFrame owner, Team t) {
		if (t.tacticsAdr < 0) {
			JOptionPane.showMessageDialog(owner, t.getName() + " has no tactics record in this EDIT.bin.");
			return false;
		}
		TacticsDialog d = new TacticsDialog(owner, t);
		d.setVisible(true);
		return d.changed;
	}

	private TacticsDialog(JFrame owner, Team t) {
		super(owner, "Squad and tactics - " + t.getName(), true);
		this.owner = owner;
		team = t;
		tac = new Tactics(t);

		starters.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		starters.getColumnModel().getColumn(1).setPreferredWidth(160);
		starters.getSelectionModel().addListSelectionListener(new javax.swing.event.ListSelectionListener() {
			public void valueChanged(javax.swing.event.ListSelectionEvent e) {
				if (!loading && starters.getSelectedRow() >= 0) select(starters.getSelectedRow());
			}
		});
		starters.addMouseListener(new MouseAdapter() {
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) editPlayer(starters.getSelectedRow());
			}
		});
		bench.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		bench.getColumnModel().getColumn(1).setPreferredWidth(160);
		benchModel.setNumbersEditable(false);
		bench.addMouseListener(new MouseAdapter() {
			public void mouseClicked(MouseEvent e) {
				int r = bench.getSelectedRow();
				if (e.getClickCount() == 2 && r >= 0 && PlayerDialog.edit(TacticsDialog.this.owner, benchModel.getPlayer(r))) {
					changed = true;
					reload();
				}
			}
		});

		JPanel playerBox = new JPanel(new GridBagLayout());
		playerBox.setBorder(BorderFactory.createTitledBorder("Selected player"));
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(1, 3, 1, 3);
		c.anchor = GridBagConstraints.WEST;
		c.gridy = 0;
		playerBox.add(new JLabel("Position"), c);
		playerBox.add(posCombo, c);
		c.gridy = 1;
		playerBox.add(new JLabel("Emphasis"), c);
		playerBox.add(emphCombo, c);
		c.gridy = 2;
		playerBox.add(new JLabel("Marks"), c);
		playerBox.add(markCombo, c);
		JPanel arrows = new JPanel(new GridLayout(3, 3));
		int[] grid = { 5, 4, 3, 6, -1, 2, 7, 0, 1 };
		for (int k = 0; k < 9; k++) {
			if (grid[k] < 0) {
				arrows.add(new JLabel("runs", JLabel.CENTER));
				continue;
			}
			final int bit = grid[k];
			arrowBoxes[bit] = new JCheckBox(arrowSymbol(bit));
			arrowBoxes[bit].setToolTipText(Tactics.ARROW_NAMES[bit] + " run");
			arrowBoxes[bit].addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					if (loading || sel < 0) return;
					int v = tac.arrows(sel);
					v = arrowBoxes[bit].isSelected() ? v | (1 << bit) : v & ~(1 << bit);
					tac.setArrows(sel, v);
					changed();
				}
			});
			arrows.add(arrowBoxes[bit]);
		}
		c.gridy = 3;
		c.gridwidth = 2;
		playerBox.add(arrows, c);
		posCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (loading || sel <= 0) return;
				int p = posCombo.getSelectedIndex();
				if (p == 0) {
					JOptionPane.showMessageDialog(TacticsDialog.this, "Only the first player of the squad is the goalkeeper.");
					select(sel);
					return;
				}
				tac.setPosition(sel, p);
				changed();
			}
		});
		emphCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (loading || sel < 0) return;
				tac.setEmphasis(sel, emphCombo.getSelectedIndex());
				changed();
			}
		});
		markCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (loading || sel < 0) return;
				int i = markCombo.getSelectedIndex();
				tac.setMarking(sel, i == 0 ? 255 : i - 1);
				changed();
			}
		});

		JPanel piecesBox = new JPanel(new GridBagLayout());
		piecesBox.setBorder(BorderFactory.createTitledBorder("Set pieces and captain"));
		for (int k = 0; k < 7; k++) {
			final int kk = k;
			pieces[k] = new JComboBox<String>();
			pieces[k].setPrototypeDisplayValue("00  XXXXXXXXXXXXXXXXXX");
			pieces[k].addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					if (loading || pieces[kk].getSelectedIndex() < 0) return;
					tac.setSetPiece(kk, pieces[kk].getSelectedIndex());
					changed = true;
				}
			});
			c.gridy = k;
			c.gridwidth = 1;
			piecesBox.add(new JLabel(Tactics.SET_PIECE_NAMES[k]), c);
			piecesBox.add(pieces[k], c);
		}

		JPanel slidersBox = new JPanel(new GridBagLayout());
		slidersBox.setBorder(BorderFactory.createTitledBorder("Team strategy (names to confirm in the game)"));
		for (int k = 0; k < 7; k++) {
			final int kk = k;
			sliders[k] = new JSlider(0, 100, 50);
			sliders[k].setMajorTickSpacing(25);
			sliders[k].setMinorTickSpacing(5);
			sliders[k].setSnapToTicks(true);
			sliders[k].setPaintTicks(true);
			sliders[k].setPreferredSize(new Dimension(170, 34));
			final JLabel val = new JLabel("50");
			sliders[k].addChangeListener(new ChangeListener() {
				public void stateChanged(ChangeEvent e) {
					val.setText(String.valueOf(sliders[kk].getValue()));
					if (loading || sliders[kk].getValueIsAdjusting()) return;
					tac.setSlider(kk, sliders[kk].getValue());
					changed = true;
				}
			});
			c.gridy = k;
			slidersBox.add(new JLabel(Tactics.SLIDER_NAMES[k]), c);
			slidersBox.add(sliders[k], c);
			slidersBox.add(val, c);
		}

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JButton swap = new JButton("Swap starter <-> substitute");
		swap.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				swap();
			}
		});
		JButton copy = new JButton("Copy formation from team...");
		copy.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				copyFrom();
			}
		});
		JButton close = new JButton("Close");
		close.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				dispose();
			}
		});
		copyCombo.setToolTipText("The tactics record keeps 4 copies of the formation. In the original game they are equal; "
				+ "patches change copy 1 (the one in use) and may leave old formations in the others.");
		copyCombo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				tac.setCopy(copyCombo.getSelectedIndex());
				reload();
			}
		});
		JButton toAll = new JButton("Copy to the other 3");
		toAll.setToolTipText("Makes the 4 copies of the formation equal to this one, as in the original game.");
		toAll.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				tac.copyToOtherCopies();
				changed = true;
				reload();
			}
		});
		if (tac.isCompact()) {
			copyCombo.setEnabled(false);
			toAll.setEnabled(false);
			markCombo.setEnabled(false);
			copyCombo.setToolTipText("Copa Libertadores tactics (dt04.img #38) store a single formation.");
			markCombo.setToolTipText("Not stored in the compact dt04.img #38 tactics format.");
		}
		buttons.add(swap);
		buttons.add(copy);
		buttons.add(new JLabel("  Formation"));
		buttons.add(copyCombo);
		buttons.add(toAll);
		buttons.add(shape);
		buttons.add(new JLabel("  Drag the players. Changes stay in memory until File > Save."));
		buttons.add(close);

		JPanel lists = new JPanel(new GridLayout(2, 1));
		JScrollPane ss = new JScrollPane(starters);
		ss.setBorder(BorderFactory.createTitledBorder("Starters (formation order)"));
		JScrollPane bs = new JScrollPane(bench);
		bs.setBorder(BorderFactory.createTitledBorder("Substitutes and reserves"));
		lists.add(ss);
		lists.add(bs);
		lists.setPreferredSize(new Dimension(330, 560));

		JPanel side = new JPanel();
		side.setLayout(new javax.swing.BoxLayout(side, javax.swing.BoxLayout.Y_AXIS));
		side.add(playerBox);
		side.add(piecesBox);
		side.add(slidersBox);

		JPanel centre = new JPanel(new BorderLayout());
		centre.add(pitch, BorderLayout.CENTER);
		getContentPane().add(lists, BorderLayout.WEST);
		getContentPane().add(centre, BorderLayout.CENTER);
		getContentPane().add(new JScrollPane(side), BorderLayout.EAST);
		getContentPane().add(buttons, BorderLayout.SOUTH);
		reload();
		select(0);
		setSize(1240, 720);
		setLocationRelativeTo(owner);
	}

	private static String arrowSymbol(int bit) {
		String[] s = { "↓", "↘", "→", "↗", "↑", "↖", "←", "↙" };
		return s[bit];
	}

	private String label(int slot) {
		Player p = team.player(slot);
		return p == null ? "(slot " + (slot + 1) + " empty)" : team.number(slot) + "  " + p.getName();
	}

	private void reload() {
		loading = true;
		startersModel.fireTableDataChanged();
		java.util.List<Player> rest = new java.util.ArrayList<Player>();
		for (int i = 11; i < EditFile.SQUAD_MAX; i++) {
			if (team.player(i) != null) rest.add(team.player(i));
		}
		benchModel.showList(rest, null);
		markCombo.removeAllItems();
		markCombo.addItem("(nobody)");
		for (int i = 0; i < 11; i++) markCombo.addItem("Opponent's player " + (i + 1));
		for (int k = 0; k < 7; k++) {
			pieces[k].removeAllItems();
			for (int i = 0; i < EditFile.SQUAD_MAX; i++) pieces[k].addItem(label(i));
			int v = tac.setPiece(k);
			pieces[k].setSelectedIndex(v < EditFile.SQUAD_MAX ? v : -1);
		}
		for (int k = 0; k < 7; k++) sliders[k].setValue(tac.slider(k));
		shape.setText(tac.shape() + (tac.copiesEqual() ? "  (4 copies equal)" : "  (copies differ)"));
		loading = false;
		pitch.repaint();
		if (sel >= 0) select(sel);
	}

	private void select(int i) {
		sel = i;
		loading = true;
		if (starters.getSelectedRow() != i) starters.getSelectionModel().setSelectionInterval(i, i);
		posCombo.setSelectedIndex(tac.position(i));
		posCombo.setEnabled(i > 0);
		int e = tac.emphasis(i);
		emphCombo.setSelectedIndex(e >= 0 && e < 3 ? e : 1);
		int m = tac.marking(i);
		markCombo.setSelectedIndex(m == 255 || m > 10 ? 0 : m + 1);
		int a = tac.arrows(i);
		for (int k = 0; k < 8; k++) arrowBoxes[k].setSelected(((a >> k) & 1) == 1);
		loading = false;
		pitch.repaint();
	}

	private void changed() {
		changed = true;
		startersModel.fireTableRowsUpdated(0, 10);
		shape.setText(tac.shape() + (tac.copiesEqual() ? "  (4 copies equal)" : "  (copies differ)"));
		pitch.repaint();
	}

	private void editPlayer(int row) {
		Player p = row < 0 ? null : team.player(row);
		if (p != null && PlayerDialog.edit(owner, p)) {
			changed = true;
			reload();
		}
	}

	private void swap() {
		int a = starters.getSelectedRow(), r = bench.getSelectedRow();
		if (a < 0 || r < 0) {
			JOptionPane.showMessageDialog(this, "Select a starter and a substitute.");
			return;
		}
		int b = team.indexOf(benchModel.getPlayer(r).getId());
		team.swapSlots(a, b);
		changed = true;
		reload();
	}

	private void copyFrom() {
		java.util.List<Team> withTac = new java.util.ArrayList<Team>();
		for (Team t : team.file.teams) {
			if (t.tacticsAdr >= 0 && t != team) withTac.add(t);
		}
		Team[] arr = withTac.toArray(new Team[0]);
		JComboBox<Team> cb = new JComboBox<Team>(arr);
		cb.setRenderer(new javax.swing.DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> l, Object v, int i, boolean s, boolean f) {
				Team t = (Team) v;
				return super.getListCellRendererComponent(l, t == null ? "" : t.getName() + "   (" + new Tactics(t).shape() + ")", i, s, f);
			}
		});
		cb.setMaximumRowCount(25);
		if (JOptionPane.showConfirmDialog(this, cb, "Copy the formation of", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION
				|| cb.getSelectedItem() == null) return;
		tac.copyFormation(new Tactics((Team) cb.getSelectedItem()));
		changed = true;
		reload();
	}

	private class StartersModel extends AbstractTableModel {
		final String[] cols = { "No.", "Name", "Pos", "Plays" };

		public int getRowCount() {
			return 11;
		}

		public int getColumnCount() {
			return cols.length;
		}

		public String getColumnName(int c) {
			return cols[c];
		}

		public Object getValueAt(int r, int c) {
			Player p = team.player(r);
			switch (c) {
			case 0:
				return p == null ? "" : String.valueOf(team.number(r));
			case 1:
				return p == null ? "(empty)" : p.getName();
			case 2:
				return PlayerFields.POSITIONS[tac.position(r)];
			default:
				if (p == null) return "";
				int pos = tac.position(r);
				return p.canPlay(pos) || p.get("regPos") == pos ? "yes" : "no";
			}
		}
	}

	/** The pitch, team attacking upwards. */
	private class Pitch extends JComponent {
		private int drag = -1;

		Pitch() {
			setPreferredSize(new Dimension(420, 560));
			MouseAdapter m = new MouseAdapter() {
				public void mousePressed(MouseEvent e) {
					int hit = hit(e.getX(), e.getY());
					if (hit >= 0) {
						select(hit);
						drag = hit > 0 ? hit : -1;
					}
				}

				public void mouseDragged(MouseEvent e) {
					if (drag <= 0) return;
					int[] p = toPitch(e.getX(), e.getY());
					tac.setPosition(drag, p[0], p[1]);
					changed();
				}

				public void mouseReleased(MouseEvent e) {
					if (drag > 0) {
						tac.updateLane(drag);
						changed();
						select(drag);
					}
					drag = -1;
				}
			};
			addMouseListener(m);
			addMouseMotionListener(m);
		}

		private int mx() {
			return 20;
		}

		private int pw() {
			return getWidth() - 40;
		}

		private int ph() {
			return getHeight() - 40;
		}

		/** Own half shown larger: depth 0..DEPTH fills the pitch height. */
		private int sx(int across) {
			return mx() + across * pw() / Tactics.WIDTH;
		}

		private int sy(int depth) {
			return 20 + ph() - depth * ph() / Tactics.DEPTH;
		}

		private int[] toPitch(int x, int y) {
			int across = (x - mx()) * Tactics.WIDTH / Math.max(1, pw());
			int depth = (20 + ph() - y) * Tactics.DEPTH / Math.max(1, ph());
			return new int[] { depth, across };
		}

		private int hit(int x, int y) {
			for (int i = 10; i >= 0; i--) {
				int px = sx(tac.across(i)), py = i == 0 ? sy(0) - 12 : sy(tac.depth(i));
				if (Math.abs(x - px) <= 16 && Math.abs(y - py) <= 16) return i;
			}
			return -1;
		}

		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0;
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(46, 125, 50));
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(new Color(255, 255, 255, 170));
			g.setStroke(new BasicStroke(2));
			int x0 = mx(), y0 = 20, w = pw(), h = ph();
			g.drawRect(x0, y0, w, h);
			g.drawLine(x0, y0, x0 + w, y0); // halfway line at the top
			g.drawArc(x0 + w / 2 - w / 7, y0 - w / 7, 2 * w / 7, 2 * w / 7, 180, 180);
			int bw = w * 60 / 100, bh = h * 16 / 50;
			g.drawRect(x0 + (w - bw) / 2, y0 + h - bh, bw, bh);
			int gw = w * 27 / 100, gh = h * 6 / 50;
			g.drawRect(x0 + (w - gw) / 2, y0 + h - gh, gw, gh);
			Color shirt = team.hasKits() ? team.getShirtColor(0, 0) : Color.RED;
			Color text = shirt.getRed() + shirt.getGreen() + shirt.getBlue() > 400 ? Color.BLACK : Color.WHITE;
			g.setFont(getFont().deriveFont(Font.BOLD, 11f));
			for (int i = 0; i < 11; i++) {
				int px = sx(tac.across(i)), py = i == 0 ? sy(0) - 12 : sy(tac.depth(i));
				int a = tac.arrows(i);
				g.setColor(Color.YELLOW);
				for (int k = 0; k < 8; k++) {
					if (((a >> k) & 1) == 0) continue;
					double ang = Math.toRadians(90 - 45 * k); // bit 0 = back (down on screen), then clockwise
					int ex = px + (int) Math.round(Math.cos(ang) * 30), ey = py + (int) Math.round(Math.sin(ang) * 30);
					g.drawLine(px, py, ex, ey);
					g.fillOval(ex - 3, ey - 3, 6, 6);
				}
				g.setColor(i == 0 && team.hasKits() ? team.getShirtColor(2, 0) : shirt);
				g.fillOval(px - 13, py - 13, 26, 26);
				g.setColor(i == sel ? Color.YELLOW : Color.BLACK);
				g.drawOval(px - 13, py - 13, 26, 26);
				String num = team.player(i) == null ? "?" : String.valueOf(team.number(i));
				g.setColor(i == 0 && team.hasKits() ? Color.BLACK : text);
				g.drawString(num, px - g.getFontMetrics().stringWidth(num) / 2, py + 4);
				Player p = team.player(i);
				String lbl = PlayerFields.POSITIONS[tac.position(i)] + (p == null ? "" : " " + p.getShirtName());
				g.setColor(Color.WHITE);
				g.drawString(lbl, px - g.getFontMetrics().stringWidth(lbl) / 2, py + 26);
			}
		}
	}
}
