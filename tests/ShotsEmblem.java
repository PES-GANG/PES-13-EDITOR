import editor.*;
import java.io.File;
import javax.swing.*;

/** HOME=<home with .pes2013editor.properties gameFolder=...> xvfb-run java ... ShotsEmblem EDIT.bin outdir id... */
public class ShotsEmblem {
	public static void main(final String[] a) throws Exception {
		final Editor[] ed = new Editor[1];
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { ed[0] = new Editor(); ed[0].setVisible(true); ed[0].open(new File(a[0])); } });
		Thread.sleep(1500);
		final JTabbedPane tabs = Shots.find(ed[0].getContentPane(), JTabbedPane.class);
		final JList<?> list = Shots.find(tabs.getComponentAt(0), JList.class);
		for (int n = 2; n < a.length; n++) {
			final int id = Integer.parseInt(a[n]);
			SwingUtilities.invokeAndWait(new Runnable() { public void run() {
				for (int i = 0; i < list.getModel().getSize(); i++) { Object o = list.getModel().getElementAt(i); if (o instanceof Team && ((Team) o).id == id) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); } }
			} });
			Thread.sleep(1200);
			Shots.shot(ed[0].getRootPane(), new File(a[1], "team_" + id + ".png"));
		}
		System.exit(0);
	}
}
