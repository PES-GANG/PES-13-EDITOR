package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

/** Add and remove teams of each league of the game's team selection. */
public class SelectionDialog extends JDialog {
	/** Groups 19..22 are internal (hidden Master League teams, training, created players, staff). */
	private static final int SHOWN = 19;
	/** The biggest list of the original game. */
	private static final int BIGGEST_ORIGINAL = 34;

	private final File game;
	private final EditFile file;
	private List<List<Integer>> groups;
	private final String[] names = new String[SHOWN];
	private final DefaultListModel<String> groupModel = new DefaultListModel<String>();
	private final DefaultListModel<String> inModel = new DefaultListModel<String>();
	private final DefaultListModel<String> allModel = new DefaultListModel<String>();
	private final JList<String> groupList = new JList<String>(groupModel);
	private final JList<String> inList = new JList<String>(inModel);
	private final JList<String> allList = new JList<String>(allModel);
	private final List<Integer> allShown = new ArrayList<Integer>();
	private final JTextField search = new JTextField(14);
	private final JCheckBox takeOut = new JCheckBox("Take it out of its other league", true);
	private boolean changed;

	public static void show(JFrame owner, File game, EditFile file) {
		try {
			new SelectionDialog(owner, game, file, GameTable.read(game, false)).setVisible(true);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(owner, e.getMessage(), "Team selection", JOptionPane.ERROR_MESSAGE);
		}
	}

	private SelectionDialog(JFrame owner, File game, EditFile file, List<List<Integer>> table) {
		super(owner, "Team selection: add and remove teams", true);
		this.game = game;
		this.file = file;
		this.groups = table;
		System.arraycopy(groupNames(file), 0, names, 0, SHOWN);
		groupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		groupList.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				if (!e.getValueIsAdjusting()) fillTeams(-1);
			}
		});
		search.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				fillAll();
			}

			public void removeUpdate(DocumentEvent e) {
				fillAll();
			}

			public void changedUpdate(DocumentEvent e) {
				fillAll();
			}
		});
		allList.addMouseListener(new java.awt.event.MouseAdapter() {
			public void mouseClicked(java.awt.event.MouseEvent e) {
				if (e.getClickCount() == 2) add();
			}
		});

		JPanel inButtons = new JPanel(new GridLayout(2, 2, 4, 4));
		inButtons.add(button("Remove", new Runnable() {
			public void run() {
				remove();
			}
		}));
		inButtons.add(button("Sort A-Z", new Runnable() {
			public void run() {
				sort();
			}
		}));
		inButtons.add(button("Move up", new Runnable() {
			public void run() {
				move(-1);
			}
		}));
		inButtons.add(button("Move down", new Runnable() {
			public void run() {
				move(1);
			}
		}));
		JPanel addPanel = new JPanel(new GridLayout(2, 1));
		addPanel.add(takeOut);
		addPanel.add(button("< Add to the league", new Runnable() {
			public void run() {
				add();
			}
		}));
		JPanel searchRow = new JPanel(new BorderLayout(4, 0));
		searchRow.add(new JLabel("Search:"), BorderLayout.WEST);
		searchRow.add(search, BorderLayout.CENTER);

		JPanel mid = new JPanel(new GridLayout(1, 3, 6, 0));
		mid.setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));
		mid.add(column("Leagues", null, groupList, null));
		mid.add(column("Teams in the league", null, inList, inButtons));
		mid.add(column("All teams", searchRow, allList, addPanel));

		JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		south.add(new JLabel("Only the team selection screen changes.  "));
		south.add(button("Load original", new Runnable() {
			public void run() {
				loadOriginal();
			}
		}));
		south.add(button("Save to game", new Runnable() {
			public void run() {
				save();
			}
		}));
		south.add(button("Close", new Runnable() {
			public void run() {
				close();
			}
		}));
		getContentPane().add(mid, BorderLayout.CENTER);
		getContentPane().add(south, BorderLayout.SOUTH);
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		addWindowListener(new java.awt.event.WindowAdapter() {
			public void windowClosing(java.awt.event.WindowEvent e) {
				close();
			}
		});
		fillGroups(0);
		fillTeams(-1);
		setSize(900, 580);
		setLocationRelativeTo(owner);
	}

	/** Names of the leagues shown in the team selection, with the names edited in this EDIT.bin. */
	static String[] groupNames(EditFile file) {
		LeagueData data = new LeagueData(file);
		String[] names = new String[SHOWN];
		for (int k = 0; k < SHOWN; k++) {
			names[k] = Leagues.GAME_GROUPS[k];
			for (int e = 0; e < LeagueData.CLUB_LEAGUES; e++) {
				if (LeagueData.ENTRIES[e].defaultName.equalsIgnoreCase(names[k])) names[k] = data.displayName(LeagueData.ENTRIES[e]);
			}
		}
		return names;
	}

	private static JButton button(String text, final Runnable action) {
		JButton b = new JButton(text);
		b.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
		return b;
	}

	private static JPanel column(String title, JComponent top, JList<String> list, JComponent bottom) {
		JPanel p = new JPanel(new BorderLayout(2, 4));
		p.setBorder(BorderFactory.createTitledBorder(title));
		if (top != null) p.add(top, BorderLayout.NORTH);
		p.add(new JScrollPane(list), BorderLayout.CENTER);
		if (bottom != null) p.add(bottom, BorderLayout.SOUTH);
		return p;
	}

	private String teamName(int id) {
		Team t = file.teamById.get(id);
		return t != null ? t.getName() : "Team " + id;
	}

	private void fillGroups(int select) {
		groupModel.clear();
		for (int k = 0; k < SHOWN; k++) groupModel.addElement(names[k] + "  (" + groups.get(k).size() + ")");
		groupList.setSelectedIndex(select);
	}

	private List<Integer> current() {
		int k = groupList.getSelectedIndex();
		return k < 0 ? null : groups.get(k);
	}

	private void fillTeams(int select) {
		inModel.clear();
		List<Integer> g = current();
		if (g != null) {
			for (int id : g) inModel.addElement(teamName(id));
			if (select >= 0 && select < g.size()) {
				inList.setSelectedIndex(select);
				inList.ensureIndexIsVisible(select);
			}
		}
		fillAll();
	}

	private void fillAll() {
		allModel.clear();
		allShown.clear();
		String q = search.getText().trim().toLowerCase();
		List<Integer> g = current();
		for (Team t : file.teams) {
			if (t.isLibertadores() || (g != null && g.contains(t.id)) || !t.getName().toLowerCase().contains(q)) continue;
			allShown.add(t.id);
		}
		Collections.sort(allShown, byName());
		for (int id : allShown) {
			String where = "";
			for (int k = 0; k < SHOWN && where.isEmpty(); k++) {
				if (groups.get(k).contains(id)) where = "   - " + names[k];
			}
			allModel.addElement(teamName(id) + where);
		}
	}

	private Comparator<Integer> byName() {
		return new Comparator<Integer>() {
			public int compare(Integer a, Integer b) {
				return teamName(a).compareToIgnoreCase(teamName(b));
			}
		};
	}

	/** Redraws after an edit, keeping the league and the search. */
	private void edited(int select) {
		changed = true;
		fillGroups(groupList.getSelectedIndex());
		fillTeams(select);
	}

	private void add() {
		List<Integer> g = current();
		int[] picked = allList.getSelectedIndices();
		if (g == null || picked.length == 0) return;
		for (int i : picked) {
			Integer id = allShown.get(i);
			if (takeOut.isSelected()) {
				for (int k = 0; k < SHOWN; k++) groups.get(k).remove(id);
			}
			g.add(id);
		}
		edited(g.size() - 1);
	}

	private void remove() {
		List<Integer> g = current();
		int[] picked = inList.getSelectedIndices();
		if (g == null || picked.length == 0) return;
		for (int i = picked.length - 1; i >= 0; i--) g.remove(picked[i]);
		edited(Math.min(picked[0], g.size() - 1));
	}

	private void move(int by) {
		List<Integer> g = current();
		int i = inList.getSelectedIndex();
		if (g == null || i < 0 || i + by < 0 || i + by >= g.size()) return;
		Collections.swap(g, i, i + by);
		edited(i + by);
	}

	private void sort() {
		if (current() == null) return;
		Collections.sort(current(), byName());
		edited(-1);
	}

	private void loadOriginal() {
		try {
			groups = GameTable.read(game, true);
			changed = true;
			fillGroups(Math.max(0, groupList.getSelectedIndex()));
			fillTeams(-1);
			JOptionPane.showMessageDialog(this, "The original lists are loaded. Press Save to game to apply them.");
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage());
		}
	}

	private boolean save() {
		StringBuilder big = new StringBuilder();
		for (int k = 0; k < SHOWN; k++) {
			if (groups.get(k).isEmpty()) {
				JOptionPane.showMessageDialog(this, names[k] + " has no teams. Every league needs at least one.");
				return false;
			}
			if (groups.get(k).size() > BIGGEST_ORIGINAL) big.append("\n").append(names[k]).append(": ").append(groups.get(k).size());
		}
		if (big.length() > 0 && JOptionPane.showConfirmDialog(this, "These leagues have more than " + BIGGEST_ORIGINAL
				+ " teams, the biggest list of the original game. Not tested in game:" + big + "\n\nSave anyway?", "Team selection",
				JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return false;
		try {
			StringBuilder out = new StringBuilder("Saved. Restart the game to see it.\n");
			for (File f : GameTable.write(game, groups)) out.append("\n").append(f.getPath());
			changed = false;
			JOptionPane.showMessageDialog(this, out.toString());
			return true;
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}

	private void close() {
		if (changed) {
			int a = JOptionPane.showConfirmDialog(this, "Save the changes to the game?", "Team selection",
					JOptionPane.YES_NO_CANCEL_OPTION);
			if (a == JOptionPane.CANCEL_OPTION || a == JOptionPane.CLOSED_OPTION) return;
			if (a == JOptionPane.YES_OPTION && !save()) return;
		}
		dispose();
	}
}
