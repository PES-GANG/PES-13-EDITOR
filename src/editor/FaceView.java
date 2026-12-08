package editor;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.swing.JPanel;

/**
 * Interactive 3D preview of a head (face + hair): drag horizontally/vertically to orbit (yaw & pitch),
 * mouse wheel to zoom, double-click to reset view. Uses 1x rendering while dragging for smooth motion
 * and 2x supersampled anti-aliasing when idle.
 */
public class FaceView extends JPanel {
	private static final int SIZE = 400;
	private static final double DEFAULT_YAW = 18.0;
	private static final double DEFAULT_PITCH = 0.0;
	private static final double DEFAULT_ZOOM = 1.0;

	private FaceModel face, hair;
	private double yaw = DEFAULT_YAW;
	private double pitch = DEFAULT_PITCH;
	private double zoom = DEFAULT_ZOOM;
	private int lastX, lastY;
	private boolean dragging;
	private BufferedImage cached;
	private String message = "Choose a face";

	public FaceView() {
		setPreferredSize(new Dimension(SIZE, SIZE));
		setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
		MouseAdapter m = new MouseAdapter() {
			public void mousePressed(MouseEvent e) {
				lastX = e.getX();
				lastY = e.getY();
				dragging = true;
			}

			public void mouseDragged(MouseEvent e) {
				yaw += (e.getX() - lastX) * 0.65;
				pitch = clamp(pitch + (e.getY() - lastY) * 0.45, -55.0, 55.0);
				lastX = e.getX();
				lastY = e.getY();
				invalidateRender();
				repaint();
			}

			public void mouseReleased(MouseEvent e) {
				if (dragging) {
					dragging = false;
					invalidateRender();
					repaint();
				}
			}

			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) resetView();
			}

			public void mouseWheelMoved(MouseWheelEvent e) {
				double factor = e.getWheelRotation() < 0 ? 1.12 : (1.0 / 1.12);
				zoom = clamp(zoom * factor, 0.55, 2.20);
				invalidateRender();
				repaint();
			}
		};
		addMouseListener(m);
		addMouseMotionListener(m);
		addMouseWheelListener(m);
	}

	private static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}

	public void resetView() {
		yaw = DEFAULT_YAW;
		pitch = DEFAULT_PITCH;
		zoom = DEFAULT_ZOOM;
		dragging = false;
		invalidateRender();
		repaint();
	}

	private void invalidateRender() {
		cached = null;
	}

	/** Shows already-parsed FaceModel instances (either may be null). */
	public void showModels(FaceModel faceModel, FaceModel hairModel, String emptyMessage) {
		this.face = faceModel;
		this.hair = hairModel;
		this.message = (face == null && hair == null)
				? (emptyMessage == null || emptyMessage.isEmpty() ? "Choose a face" : emptyMessage)
				: "";
		invalidateRender();
		repaint();
	}

	/** Loads the two files (either may be null) and returns a note about what could not be shown, or "". */
	public String show(File faceBin, File hairBin) {
		StringBuilder note = new StringBuilder();
		FaceModel f = read(faceBin, note);
		FaceModel h = read(hairBin, note);
		showModels(f, h, note.length() > 0 ? "No preview" : "Choose a face");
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
		if (cached == null) {
			int ss = (dragging || (face == null && hair == null)) ? 1 : 2;
			cached = FaceModel.render(SIZE, yaw, pitch, zoom, ss, face, hair);
		}
		g.drawImage(cached, 0, 0, null);
		if (!message.isEmpty()) {
			g.setColor(Color.WHITE);
			FontMetrics fm = g.getFontMetrics();
			g.drawString(message, SIZE / 2 - fm.stringWidth(message) / 2, SIZE / 2);
		}
	}
}
