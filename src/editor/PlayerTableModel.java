package editor;

import java.util.ArrayList;
import java.util.List;

import javax.swing.table.AbstractTableModel;

/** Rows of players: a team's squad (with slot and number) or any player list. */
public class PlayerTableModel extends AbstractTableModel {
	private static final String[] COLS = { "No.", "Name", "Pos", "Age", "Rating", "ID" };
	private Team team;
	private final List<Player> rows = new ArrayList<Player>();
	private final List<Integer> slots = new ArrayList<Integer>();
	private boolean numbersEditable = true;

	public void showTeam(Team t, String filter) {
		team = t;
		rows.clear();
		slots.clear();
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			Player p = t.player(i);
			if (p != null && matches(p, filter)) {
				rows.add(p);
				slots.add(i);
			}
		}
		fireTableDataChanged();
	}

	public void showList(List<Player> list, String filter) {
		team = null;
		rows.clear();
		slots.clear();
		for (Player p : list) {
			if (matches(p, filter)) {
				rows.add(p);
				slots.add(-1);
			}
		}
		fireTableDataChanged();
	}

	private static boolean matches(Player p, String f) {
		if (f == null || f.trim().isEmpty()) return true;
		String s = f.trim().toLowerCase();
		return p.getName().toLowerCase().contains(s) || p.getShirtName().toLowerCase().contains(s)
				|| String.valueOf(p.getId()).equals(s);
	}

	public void setNumbersEditable(boolean b) {
		numbersEditable = b;
	}

	public Team getTeam() {
		return team;
	}

	public Player getPlayer(int row) {
		return rows.get(row);
	}

	public int getSlot(int row) {
		return slots.get(row);
	}

	public int getRowCount() {
		return rows.size();
	}

	public int getColumnCount() {
		return COLS.length;
	}

	public String getColumnName(int c) {
		return COLS[c];
	}

	public Class<?> getColumnClass(int c) {
		return c == 1 || c == 2 ? String.class : Integer.class;
	}

	public boolean isCellEditable(int r, int c) {
		return c == 0 && team != null && numbersEditable;
	}

	public Object getValueAt(int r, int c) {
		Player p = rows.get(r);
		switch (c) {
		case 0:
			return team == null ? null : team.number(slots.get(r));
		case 1:
			return p.getName();
		case 2:
			return p.getPositionName();
		case 3:
			return p.get("age");
		case 4:
			return p.rating();
		default:
			return p.getId();
		}
	}

	public void setValueAt(Object v, int r, int c) {
		if (c == 0 && team != null && v instanceof Integer) {
			int n = (Integer) v;
			if (n >= 1 && n <= 99) team.setNumber(slots.get(r), n);
		}
	}
}
