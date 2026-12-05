import editor.*;
import java.io.File;
import javax.swing.*;

/** xvfb-run java -cp build/classes:build/tests ShotsTextures <game folder> <out dir> */
public class ShotsTextures {
	public static void main(final String[] a) throws Exception {
		final TextureBrowser[] b = new TextureBrowser[1];
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { b[0] = new TextureBrowser(new File(a[0])); b[0].setVisible(true); b[0].select("dt04.img"); } });
		Thread.sleep(6000);
		final JList<?> l = Shots.find(b[0].getContentPane(), JList.class);
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { l.setSelectedIndex(12); } });
		Thread.sleep(800);
		Shots.shot(b[0].getRootPane(), new File(a[1], "textures_dt04.png"));
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { b[0].select("dt0b.img"); } });
		Thread.sleep(8000);
		SwingUtilities.invokeAndWait(new Runnable() { public void run() { l.setSelectedIndex(3); } });
		Thread.sleep(800);
		Shots.shot(b[0].getRootPane(), new File(a[1], "textures_dt0b.png"));
		System.exit(0);
	}
}
