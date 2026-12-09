package editor;

import java.awt.GridLayout;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Tools > Create new team. */
public class NewTeamDialog {
	private static final String TITLE = "Create new team";

	/** Returns true when a team was created. */
	public static boolean show(JFrame owner, File game, EditFile file) {
		try {
			Set<Integer> database = NewTeam.databaseIds(game);
			final List<Team> sources = new ArrayList<Team>();
			for (Team t : file.teams) {
				if (!t.isLibertadores() && t.nameAdr >= 0 && t.kitAdr >= 0 && t.tacticsAdr >= 0 && database.contains(t.id)) sources.add(t);
			}
			Collections.sort(sources, new Comparator<Team>() {
				public int compare(Team a, Team b) {
					return a.getName().compareToIgnoreCase(b.getName());
				}
			});
			JTextField name = new JTextField(20);
			JTextField shortName = new JTextField(4);
			JComboBox<Team> from = new JComboBox<Team>(sources.toArray(new Team[0]));
			JComboBox<String> league = new JComboBox<String>(SelectionDialog.groupNames(file));
			JPanel p = new JPanel(new GridLayout(0, 1, 0, 2));
			p.add(new JLabel("Name:"));
			p.add(name);
			p.add(new JLabel("Short name (3 letters):"));
			p.add(shortName);
			p.add(new JLabel("Copy squad, kits, tactics and emblem from:"));
			p.add(from);
			p.add(new JLabel("League in the team selection:"));
			p.add(league);
			p.add(new JLabel("<html><i>The squad is the same players as the copied team:<br>change them afterwards with transfers.</i></html>"));
			while (true) {
				if (JOptionPane.showConfirmDialog(owner, p, TITLE, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
						!= JOptionPane.OK_OPTION) return false;
				if (!name.getText().trim().isEmpty() && !shortName.getText().trim().isEmpty() && from.getSelectedItem() != null) break;
				JOptionPane.showMessageDialog(owner, "Write the name and the short name.", TITLE, JOptionPane.WARNING_MESSAGE);
			}
			NewTeam.create(game, file, (Team) from.getSelectedItem(), name.getText(), shortName.getText(), league.getSelectedIndex());
			JOptionPane.showMessageDialog(owner, name.getText().trim() + " was created.\n\n"
					+ "Now press File > Save to write the EDIT.bin, then restart the game.", TITLE, JOptionPane.INFORMATION_MESSAGE);
			return true;
		} catch (IOException e) {
			JOptionPane.showMessageDialog(owner, e.getMessage(), TITLE, JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}
}
