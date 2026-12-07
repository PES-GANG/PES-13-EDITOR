import editor.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

/** xvfb-run java -cp build/classes:build/tests Shots003 EDIT.bin outdir [gdb] : Teams tab grouped by league, tactics window, GDB windows. */
public class Shots003 {
	public static void main(final String[] a) throws Exception {
		final Editor[] ed = new Editor[1];
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { ed[0] = new Editor(); ed[0].setVisible(true); ed[0].open(new File(a[0])); } });
		Thread.sleep(1500);
		final JTabbedPane tabs = Shots.find(ed[0].getContentPane(), JTabbedPane.class);
		final JList<?> list = Shots.find(tabs.getComponentAt(0), JList.class);
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { list.setSelectedIndex(1); } });
		Thread.sleep(800);
		Shots.shot(ed[0].getRootPane(), new File(a[1], "teams.png"));
		final EditFile f = (EditFile) Shots.get(ed[0], "file");
		dialog(new Runnable() { public void run() { TacticsDialog.show(ed[0], f.teamById.get(108)); } }, new File(a[1], "tactics.png"));
		if (a.length > 2) {
			final Gdb g = new Gdb(new File(a[2]));
			dialog(new Runnable() { public void run() { GameKitsDialog.show(ed[0], f.teamById.get(101)); } }, new File(a[1], "kits.png"));
			Player p = null; for (Player x : f.players) if (x.getId() == 39216) p = x;
			final Player pp = p;
			dialog(new Runnable() { public void run() { GdbDialogs.face(ed[0], g, pp); } }, new File(a[1], "face.png"));
		}
		System.exit(0);
	}

	static void dialog(final Runnable r, File out) throws Exception {
		new Thread(new Runnable() { public void run() { try { SwingUtilities.invokeAndWait(r); } catch (Exception e) { e.printStackTrace(); } } }).start();
		Thread.sleep(2000);
		for (Window w : Window.getWindows()) {
			if (w instanceof JDialog && w.isVisible()) {
				Shots.shot(((JDialog) w).getRootPane(), out);
				w.dispose();
			}
		}
		Thread.sleep(500);
	}
}
