import editor.*;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** args: a folder with the game's img\dt04.img and (optionally) img\dt0f.img. Works on a throwaway copy of the setup. */
public class GameTableTest {
	static int failed;

	static void check(boolean ok, String what) {
		System.out.println((ok ? "OK   " : "FAIL ") + what);
		if (!ok) failed++;
	}

	public static void main(String[] args) throws Exception {
		File game = Files.createTempDirectory("game").toFile();
		new File(game, "img").mkdirs();
		for (String n : new String[] { "dt04.img", "dt0f.img" }) {
			File f = new File(args[0], "img/" + n);
			if (f.isFile()) Files.createSymbolicLink(new File(game, "img/" + n).toPath(), f.getAbsoluteFile().toPath());
		}
		new File(game, "kitserver").mkdirs();
		Files.write(new File(game, "kitserver/config.txt").toPath(), "[afs2fs]\nimg.dir = \"root\"\n".getBytes("UTF-8"));
		List<List<Integer>> a = GameTable.read(game, false);
		check(a.size() == 23, "23 groups");
		List<List<Integer>> b = new ArrayList<List<Integer>>();
		for (List<Integer> g : a) b.add(new ArrayList<Integer>(g));
		for (int i = 0; i < 12; i++) b.get(14).add(b.get(18).remove(0));
		b.get(15).remove(Integer.valueOf(199));
		List<File> out = GameTable.write(game, b);
		boolean dlc = new File(game, "img/dt0f.img").exists();
		check(out.size() == (dlc ? 2 : 1), out.size() + " copies written");
		check(GameTable.read(game, false).equals(b), "read back the new lists");
		check(GameTable.read(game, true).equals(a), "original untouched");
		check(b.get(14).size() == a.get(14).size() + 12, "league grew to " + b.get(14).size());
		GameTable.write(game, a);
		check(GameTable.read(game, false).equals(a), "back to the original lists");
		if (failed > 0) System.exit(1);
	}
}
