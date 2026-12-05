import editor.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

/** xvfb-run java -cp build/classes:build/tests Shots EDIT.bin outdir : screenshots of the main tabs and the player dialog. */
public class Shots {
	static void shot(Component c, File f) throws Exception {
		BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		c.paintAll(g);
		g.dispose();
		ImageIO.write(img, "png", f);
	}

	public static void main(final String[] a) throws Exception {
		final Editor[] ed = new Editor[1];
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { ed[0] = new Editor(); ed[0].setVisible(true); ed[0].open(new File(a[0])); } });
		Thread.sleep(1500);
		final JTabbedPane tabs = find(ed[0].getContentPane(), JTabbedPane.class);
		final JList<?> list = find(tabs.getComponentAt(0), JList.class);
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { list.setSelectedIndex(45); } });
		Thread.sleep(800);
		shot(ed[0].getRootPane(), new File(a[1], "teams.png"));
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { tabs.setSelectedIndex(1); } });
		Thread.sleep(800);
		shot(ed[0].getRootPane(), new File(a[1], "transfers.png"));
		final EditFile f = (EditFile) get(ed[0], "file");
		Player messi = null;
		for (Player p : f.players) if (p.getName().equals("MESSI")) messi = p;
		final Player m = messi;
		new Thread(new Runnable() { public void run() { try { SwingUtilities.invokeAndWait(new Runnable() { public void run() { PlayerDialog.edit(ed[0], m); } }); } catch (Exception e) { e.printStackTrace(); } } }).start();
		Thread.sleep(1500);
		for (Window w : Window.getWindows()) {
			if (w instanceof JDialog && w.isVisible()) {
				JDialog d = (JDialog) w;
				JTabbedPane pt = find(d.getContentPane(), JTabbedPane.class);
				for (int i = 0; i < pt.getTabCount(); i++) {
					final int k = i; final JTabbedPane p = pt;
					SwingUtilities.invokeAndWait(new Runnable() { public void run() { p.setSelectedIndex(k); } });
					Thread.sleep(400);
					shot(d.getRootPane(), new File(a[1], "player" + i + ".png"));
				}
				System.out.println("dialog size " + d.getSize());
			}
		}
		System.exit(0);
	}

	static Object get(Object o, String field) throws Exception {
		java.lang.reflect.Field fl = o.getClass().getDeclaredField(field);
		fl.setAccessible(true);
		return fl.get(o);
	}

	@SuppressWarnings("unchecked")
	static <T> T find(Component c, Class<T> k) {
		if (k.isInstance(c)) return (T) c;
		if (c instanceof Container) for (Component x : ((Container) c).getComponents()) { T r = find(x, k); if (r != null) return r; }
		return null;
	}
}
