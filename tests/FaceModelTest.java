import editor.FaceModel;
import editor.GameFaces;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** args: [output.png] [gameFolder]. Uses kitserver's example face shipped in resources/. */
public class FaceModelTest {
	public static void main(String[] args) throws Exception {
		File dir = new File("resources/kitserver/GDB/faces/EPL/Chelsea/Moses");
		long t = System.currentTimeMillis();
		FaceModel face = FaceModel.load(new File(dir, "face.bin")), hair = FaceModel.load(new File(dir, "hair.bin"));
		BufferedImage bg = FaceModel.render(400, 0);
		BufferedImage front = FaceModel.render(400, 0, 0, 1.0, 2, face, hair);
		int drawn = 0;
		for (int y = 0; y < 400; y++) {
			for (int x = 0; x < 400; x++) {
				if (front.getRGB(x, y) != bg.getRGB(x, y)) drawn++;
			}
		}
		System.out.println((drawn > 20000 ? "OK   " : "FAIL ") + "head drawn (2x SSAA), " + drawn + " pixels, "
				+ (System.currentTimeMillis() - t) + " ms");
		if (args.length > 0) {
			BufferedImage all = new BufferedImage(1200, 400, BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = all.createGraphics();
			double[] yaws = { 0, 28, 75 };
			double[] pitches = { 0, -6, 0 };
			for (int i = 0; i < 3; i++) {
				g.drawImage(FaceModel.render(400, yaws[i], pitches[i], 1.0, 2, face, hair), i * 400, 0, null);
			}
			ImageIO.write(all, "png", new File(args[0]));
		}
		if (drawn <= 20000) System.exit(1);

		if (args.length > 1) {
			File game = new File(args[1]);
			int[] ids = { 15, 1315, 2001 }; // Messi (dt0c #145), Pepe (dt0c #1445), Otsu (dt0f #156)
			BufferedImage strip = new BufferedImage(ids.length * 400, 400, BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = strip.createGraphics();
			for (int i = 0; i < ids.length; i++) {
				GameFaces.EntryRef fr = GameFaces.faceRef(ids[i], true);
				GameFaces.EntryRef hr = GameFaces.hairRef(ids[i], true);
				FaceModel gf = GameFaces.load(game, null, fr);
				FaceModel gh = GameFaces.load(game, null, hr);
				System.out.println((gf != null && gh != null ? "OK   " : "WARN ") + "game face id=" + ids[i]
						+ " face=" + fr + " hair=" + hr);
				g.drawImage(FaceModel.render(400, 18, -4, 1.0, 2, gf, gh), i * 400, 0, null);
			}
			ImageIO.write(strip, "png", new File(args[0].replace(".png", "_game.png")));
		}
	}
}
