package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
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

/** Face selector of Edit player > Appearance: kitserver face/hair BINs with a 3D preview; map.txt is written on OK. */
public class FacePanel extends JPanel {
	private final JFrame owner;
	private final Player p;
	private Gdb gdb;
	private JTextField face, hair;
	private String oldFace = "", oldHair = "";

	public FacePanel(JFrame owner, Player p) {
		super(new BorderLayout(4, 4));
		this.owner = owner;
		this.p = p;
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		Gdb g = owner instanceof Editor ? ((Editor) owner).gdb(false) : null;
		if (g != null) build(g);
		else askFolder();
	}

	private void askFolder() {
		JButton choose = new JButton("Choose game folder...");
		choose.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Gdb g = ((Editor) owner).gdb(true);
				if (g == null) return;
				removeAll();
				build(g);
				revalidate();
				repaint();
			}
		});
		JPanel c = new JPanel(new FlowLayout());
		c.add(new JLabel("Faces live in the game's kitserver folder."));
		c.add(choose);
		add(c, BorderLayout.NORTH);
	}

	/** Writes map.txt if the face or hair changed. Called by the player window's OK button. */
	public void commit() {
		if (gdb == null) return;
		String f = face.getText().trim(), h = hair.getText().trim();
		if (f.equals(oldFace) && h.equals(oldHair)) return;
		try {
			gdb.setFace(p.getId(), f, h);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "Could not write map.txt:\n" + e.getMessage());
		}
	}

	private void build(final Gdb g) {
		gdb = g;
		face = new JTextField(24);
		hair = new JTextField(24);
		try {
			String[] fh = g.face(p.getId());
			if (fh != null) {
				oldFace = fh[0];
				oldHair = fh[1];
				face.setText(oldFace);
				hair.setText(oldHair);
			}
		} catch (IOException e) {
			JOptionPane.showMessageDialog(owner, e.getMessage());
		}
		final DefaultListModel<String> found = new DefaultListModel<String>();
		final JList<String> list = new JList<String>(found);
		final List<String> all = GdbDialogs.scan(g.faces());
		final JTextField search = new JTextField(14);
		final Runnable fill = new Runnable() {
			public void run() {
				found.clear();
				String q = search.getText().trim();
				for (String s : GdbDialogs.rank(all, q.isEmpty() ? p.getName() + " " + p.getShirtName() : q, !q.isEmpty())) {
					found.addElement(s);
				}
			}
		};
		fill.run();
		search.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				fill.run();
			}
		});
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.addListSelectionListener(new ListSelectionListener() {
			public void valueChanged(ListSelectionEvent e) {
				String s = list.getSelectedValue();
				if (e.getValueIsAdjusting() || s == null) return;
				if (GdbDialogs.isHair(s)) {
					hair.setText(s);
				} else {
					face.setText(s);
					String h = GdbDialogs.matchingHair(all, s);
					hair.setText(h == null || h.equalsIgnoreCase(s) ? "" : h);
				}
			}
		});
		final FaceView view = new FaceView();
		final JLabel note = new JLabel(" ");
		DocumentListener preview = new DocumentListener() {
			private void update() {
				String n = view.show(existing(g, face.getText()), existing(g, hair.getText()));
				note.setText(n.isEmpty() ? "Drag to turn. The face is saved to map.txt when you press OK. Preview is approximate." : n);
			}

			public void insertUpdate(DocumentEvent e) {
				update();
			}

			public void removeUpdate(DocumentEvent e) {
				update();
			}

			public void changedUpdate(DocumentEvent e) {
				update();
			}
		};
		face.getDocument().addDocumentListener(preview);
		hair.getDocument().addDocumentListener(preview);
		preview.changedUpdate(null);

		JButton clear = new JButton("Remove face");
		clear.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				list.clearSelection();
				face.setText("");
				hair.setText("");
			}
		});
		JPanel fields = new JPanel(new GridLayout(0, 1));
		fields.add(GdbDialogs.row("Face BIN", face, GdbDialogs.browse(this, g, face)));
		fields.add(GdbDialogs.row("Hair BIN", hair, GdbDialogs.browse(this, g, hair)));
		JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT));
		sp.add(new JLabel("Search (Enter):"));
		sp.add(search);
		sp.add(clear);
		fields.add(sp);
		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new java.awt.Dimension(380, 260));
		scroll.setToolTipText(g.faces().getPath());
		JPanel left = new JPanel(new BorderLayout());
		left.add(fields, BorderLayout.NORTH);
		left.add(scroll, BorderLayout.CENTER);
		JPanel holder = new JPanel(new FlowLayout());
		holder.add(view);
		add(left, BorderLayout.CENTER);
		add(holder, BorderLayout.EAST);
		add(note, BorderLayout.SOUTH);
	}

	private static File existing(Gdb g, String rel) {
		File f = g.faceFile(rel.trim());
		return f != null && f.isFile() ? f : null;
	}
}
