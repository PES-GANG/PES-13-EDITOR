package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Edits one player. Changes go into the record at once; Cancel puts the old bytes back. */
public class PlayerDialog extends JDialog {
	private final Player p;
	private final byte[] backup;
	private boolean ok;
	private final List<Runnable> commits = new ArrayList<Runnable>();

	public static boolean edit(JFrame owner, Player p) {
		PlayerDialog d = new PlayerDialog(owner, p);
		d.setVisible(true);
		return d.ok;
	}

	private PlayerDialog(JFrame owner, final Player p) {
		super(owner, "Player: " + p.getName() + "  (ID " + p.getId() + ")", true);
		this.p = p;
		backup = new byte[EditFile.PLAYER_SIZE];
		System.arraycopy(p.buf(), p.adr, backup, 0, backup.length);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("General", general());
		tabs.addTab("Abilities", abilities());
		tabs.addTab("Cards", cards());
		tabs.addTab("Appearance", appearance());
		tabs.addTab("Callname", new CallnamePanel(owner, p));

		JButton okB = new JButton("OK");
		okB.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				AdxAudio.stop();
				for (Runnable r : commits) r.run();
				ok = true;
				dispose();
			}
		});
		JButton cancel = new JButton("Cancel");
		cancel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				AdxAudio.stop();
				System.arraycopy(backup, 0, p.buf(), p.adr, backup.length);
				dispose();
			}
		});
		addWindowListener(new java.awt.event.WindowAdapter() {
			public void windowClosing(java.awt.event.WindowEvent e) {
				AdxAudio.stop();
			}
		});
		JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		south.add(new JLabel("Changes stay in memory until File > Save.  "));
		south.add(okB);
		south.add(cancel);
		getContentPane().add(tabs, BorderLayout.CENTER);
		getContentPane().add(south, BorderLayout.SOUTH);
		getRootPane().setDefaultButton(okB);
		pack();
		setLocationRelativeTo(owner);
	}

	private JSpinner spinner(final Field f) {
		final JSpinner s = new JSpinner(new SpinnerNumberModel(clamp(p.get(f), f), f.min, f.max, 1));
		s.addChangeListener(new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				p.set(f, ((Number) s.getValue()).intValue());
			}
		});
		return s;
	}

	private static int clamp(int v, Field f) {
		return Math.max(f.min, Math.min(f.max, v));
	}

	private JCheckBox check(final Field f, String label) {
		final JCheckBox c = new JCheckBox(label, p.get(f) == 1);
		c.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				p.set(f, c.isSelected() ? 1 : 0);
			}
		});
		return c;
	}

	private JComboBox<String> combo(final Field f, String[] items) {
		final JComboBox<String> c = new JComboBox<String>(items);
		int v = p.get(f) - f.min;
		if (v >= 0 && v < items.length) c.setSelectedIndex(v);
		c.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				p.set(f, c.getSelectedIndex() + f.min);
			}
		});
		return c;
	}

	private static void row(JPanel grid, String label, JComponent c) {
		grid.add(new JLabel(label));
		grid.add(c);
	}

	private JComponent general() {
		JPanel grid = new JPanel(new GridLayout(0, 2, 6, 3));
		final JTextField name = new JTextField(p.getName(), 20);
		final JTextField shirt = new JTextField(p.getShirtName(), 15);
		final JTextField jp = new JTextField(p.getJapaneseName(), 20);
		commits.add(new Runnable() {
			public void run() {
				if (!name.getText().equals(p.getName())) p.setName(name.getText());
				if (!shirt.getText().equals(p.getShirtName())) p.setShirtName(shirt.getText());
				if (!jp.getText().equals(p.getJapaneseName())) p.setJapaneseName(jp.getText());
			}
		});
		row(grid, "Name", name);
		row(grid, "Shirt name", shirt);
		row(grid, "Japanese name", jp);
		final JLabel nat = new JLabel(p.file.nationName(p.get("nation")));
		final JSpinner natS = spinner(PlayerFields.get("nation"));
		natS.addChangeListener(new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				nat.setText(p.file.nationName(((Number) natS.getValue()).intValue()));
			}
		});
		JPanel natP = new JPanel(new BorderLayout(4, 0));
		natP.add(natS, BorderLayout.WEST);
		natP.add(nat, BorderLayout.CENTER);
		row(grid, "Nationality", natP);
		row(grid, "Age", spinner(PlayerFields.get("age")));
		row(grid, "Height (cm)", spinner(PlayerFields.get("height")));
		row(grid, "Weight (kg)", spinner(PlayerFields.get("weight")));
		row(grid, "Stronger foot", combo(PlayerFields.get("foot"), new String[] { "Right", "Left" }));
		row(grid, "Favoured side", combo(PlayerFields.get("favSide"), new String[] { "Right", "Left", "Both" }));
		row(grid, "Registered position", combo(PlayerFields.get("regPos"), PlayerFields.POSITIONS));
		row(grid, "Injury tolerance", combo(PlayerFields.get("injury"), new String[] { "C", "B", "A" }));
		row(grid, "Form", spinner(PlayerFields.get("form")));
		row(grid, "Weak foot accuracy", spinner(PlayerFields.get("wfAcc")));
		row(grid, "Weak foot usage", spinner(PlayerFields.get("wfFreq")));
		row(grid, "Free kick style", spinner(PlayerFields.get("fkStyle")));
		row(grid, "Penalty style", spinner(PlayerFields.get("pkStyle")));
		row(grid, "Dribble style", spinner(PlayerFields.get("dribStyle")));
		row(grid, "Drop kick style", spinner(PlayerFields.get("dropStyle")));
		row(grid, "Goal celebration 1", spinner(PlayerFields.get("celeb1")));
		row(grid, "Goal celebration 2", spinner(PlayerFields.get("celeb2")));

		JPanel pos = new JPanel(new GridLayout(0, 7, 2, 2));
		pos.setBorder(BorderFactory.createTitledBorder("Positions he can play"));
		for (int i = 0; i < PlayerFields.POSITIONS.length; i++) {
			final int k = i;
			final JCheckBox c = new JCheckBox(PlayerFields.POSITIONS[i], p.canPlay(i));
			c.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					p.setCanPlay(k, c.isSelected());
				}
			});
			pos.add(c);
		}
		JPanel all = new JPanel(new BorderLayout(4, 4));
		all.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		all.add(grid, BorderLayout.CENTER);
		all.add(pos, BorderLayout.SOUTH);
		return all;
	}

	private JComponent abilities() {
		JPanel grid = new JPanel(new GridLayout(0, 4, 8, 3));
		grid.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		for (Field f : PlayerFields.ABILITIES) {
			row(grid, f.label, spinner(f));
		}
		JPanel top = new JPanel(new BorderLayout());
		top.add(grid, BorderLayout.NORTH);
		return top;
	}

	private JCheckBox bitBox(String label, final int rel, final int bit) {
		final JCheckBox c = new JCheckBox(label, p.bit(rel, bit));
		c.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				p.setBit(rel, bit, c.isSelected());
			}
		});
		return c;
	}

	private JComponent cards() {
		JPanel pp = new JPanel(new GridLayout(0, 2, 2, 0));
		pp.setBorder(BorderFactory.createTitledBorder("Playing styles (P)"));
		for (int i = 0; i < PlayerFields.P_NAMES.length; i++) {
			pp.add(bitBox(String.format("P%02d %s", i + 1, PlayerFields.P_NAMES[i]), PlayerFields.P_BITS[i][0],
					PlayerFields.P_BITS[i][1]));
		}
		for (int i = 0; i < PlayerFields.H_NAMES.length; i++) {
			pp.add(bitBox(String.format("H%02d %s", i + 1, PlayerFields.H_NAMES[i]), PlayerFields.H_BITS[i][0],
					PlayerFields.H_BITS[i][1]));
		}
		JPanel ss = new JPanel(new GridLayout(0, 2, 2, 0));
		ss.setBorder(BorderFactory.createTitledBorder("Skills (S)"));
		for (int i = 0; i < PlayerFields.S_NAMES.length; i++) {
			ss.add(bitBox(String.format("S%02d %s", i + 1, PlayerFields.S_NAMES[i]), PlayerFields.S_BITS[i][0],
					PlayerFields.S_BITS[i][1]));
		}
		JPanel both = new JPanel(new GridLayout(1, 2, 6, 0));
		both.add(pp);
		both.add(ss);
		return new JScrollPane(both);
	}

	private JComponent appearance() {
		final FacePanel faces = new FacePanel((JFrame) getOwner(), p);
		commits.add(new Runnable() {
			public void run() {
				faces.commit();
			}
		});
		JTabbedPane sub = new JTabbedPane();
		sub.addTab("Face selector", faces);
		sub.addTab("Body and accessories", body());
		return sub;
	}

	private JComponent body() {
		JPanel grid = new JPanel(new GridLayout(0, 4, 8, 3));
		grid.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		String[] keys = { "faceId", "hairId", "boots", "skin", "eyeColor", "hairR", "hairG", "hairB", "sleeves",
				"underColor", "rWristCol", "lWristCol", "rBraceCol", "lBraceCol", "headWidth", "headLength",
				"headDepth", "neckLength", "neckWidth", "shoulderH", "shoulderW", "chest", "waist", "arm", "thigh",
				"calf", "legLength" };
		for (String k : keys) {
			Field f = PlayerFields.get(k);
			row(grid, f.label, spinner(f));
		}
		String[] flags = { "stdFace", "stdHair", "eyesDark", "gloves", "undershorts", "rWrist", "lWrist", "rBrace",
				"lBrace", "inners", "tape", "longShirt", "stripFit", "shortSocks", "cap" };
		JPanel fl = new JPanel(new GridLayout(0, 4, 2, 0));
		fl.setBorder(BorderFactory.createTitledBorder("Accessories and flags"));
		for (String k : flags) {
			Field f = PlayerFields.get(k);
			fl.add(check(f, f.label));
		}
		JPanel all = new JPanel(new BorderLayout(4, 4));
		all.add(grid, BorderLayout.NORTH);
		all.add(fl, BorderLayout.CENTER);
		return all;
	}
}
