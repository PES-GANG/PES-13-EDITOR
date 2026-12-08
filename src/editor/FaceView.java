package editor;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;

import javax.swing.JPanel;

/** 3D preview of a head (face + hair .bin); drag to turn it. */
public class FaceView extends JPanel {
	private static final int SIZE = 400;
	private FaceModel face, hair;
	private double yaw = 20;
	private int lastX;
	private String message = "Choose a face";

	public FaceView() {
		setPreferredSize(new Dimension(SIZE, SIZE));
		MouseAdapter m = new MouseAdapter() {
			public void mousePressed(MouseEvent e) {
				lastX = e.getX();
			}

			public void mouseDragged(MouseEvent e) {
				yaw += (e.getX() - lastX) * 0.6;
				lastX = e.getX();
				repaint();
			}
		};
		addMouseListener(m);
		addMouseMotionListener(m);
	}

	/** Loads the two files (either may be null) and returns a note about what could not be shown, or "". */
	public String show(File faceBin, File hairBin) {
		StringBuilder note = new StringBuilder();
		face = read(faceBin, note);
		hair = read(hairBin, note);
		message = face == null && hair == null ? (note.length() > 0 ? "No preview" : "Choose a face") : "";
		repaint();
		return note.toString();
	}

	private static FaceModel read(File f, StringBuilder note) {
		if (f == null) return null;
		try {
			return FaceModel.load(f);
		} catch (IOException e) {
			note.append(f.getName()).append(": ").append(e.getMessage()).append(' ');
			return null;
		}
	}

	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		g.drawImage(FaceModel.render(SIZE, yaw, face, hair), 0, 0, null);
		if (!message.isEmpty()) {
			g.setColor(java.awt.Color.WHITE);
			g.drawString(message, SIZE / 2 - g.getFontMetrics().stringWidth(message) / 2, SIZE / 2);
		}
	}
}
