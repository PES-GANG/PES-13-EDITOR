import editor.ImageFit;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

public class ImageFitTest {
	static boolean failed;
	static void check(boolean ok, String msg) {
		System.out.println((ok ? "OK   " : "FAIL ") + msg);
		if (!ok) failed = true;
	}

	public static void main(String[] args) {
		// a wide red badge with a white centre on a white background
		BufferedImage im = new BufferedImage(900, 600, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = im.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, 900, 600);
		g.setColor(Color.RED);
		g.fillRect(200, 200, 400, 200);
		g.setColor(Color.WHITE);
		g.fillRect(350, 250, 100, 100);
		g.dispose();
		BufferedImage cut = ImageFit.removeBackground(im);
		check(cut != im && (cut.getRGB(0, 0) >>> 24) == 0, "background removed");
		check(cut.getRGB(400, 300) == 0xFFFFFFFF, "white inside the badge stays");
		BufferedImage s = ImageFit.square(cut);
		check(s.getWidth() == 256 && s.getHeight() == 256, "256 square");
		check((s.getRGB(2, 128) >>> 24) == 255 && (s.getRGB(253, 128) >>> 24) == 255, "trimmed to the full width");
		check((s.getRGB(128, 40) >>> 24) == 0 && (s.getRGB(128, 70) >>> 24) == 255, "shape kept, not stretched");
		check(ImageFit.removeBackground(s) == s, "an already transparent PNG is left alone");
		BufferedImage busy = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++) busy.setRGB(x, y, (x * 5 % 256) << 16 | (y * 7 % 256) << 8);
		check(ImageFit.removeBackground(busy) == busy, "no flat background: untouched");
		if (failed) System.exit(1);
	}
}
