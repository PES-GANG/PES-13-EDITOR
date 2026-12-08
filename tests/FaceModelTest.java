import editor.FaceModel;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** args: [output.png]. Uses kitserver's example face shipped in resources/. */
public class FaceModelTest {
	public static void main(String[] args) throws Exception {
		File dir = new File("resources/kitserver/GDB/faces/EPL/Chelsea/Moses");
		long t = System.currentTimeMillis();
		FaceModel face = FaceModel.load(new File(dir, "face.bin")), hair = FaceModel.load(new File(dir, "hair.bin"));
		BufferedImage front = FaceModel.render(400, 0, face, hair);
		int drawn = 0;
		for (int y = 0; y < 400; y++) for (int x = 0; x < 400; x++) if ((front.getRGB(x, y) & 0xFFFFFF) != 0x3C4048) drawn++;
		System.out.println((drawn > 20000 ? "OK   " : "FAIL ") + "head drawn, " + drawn + " pixels, "
				+ (System.currentTimeMillis() - t) + " ms");
		if (args.length > 0) {
			BufferedImage all = new BufferedImage(1200, 400, BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = all.createGraphics();
			for (int i = 0; i < 3; i++) g.drawImage(FaceModel.render(400, new int[] { 0, 35, 90 }[i], face, hair), i * 400, 0, null);
			ImageIO.write(all, "png", new File(args[0]));
		}
		if (drawn <= 20000) System.exit(1);
	}
}
