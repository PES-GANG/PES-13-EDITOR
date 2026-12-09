import editor.*;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** args: a folder with the game's img\dt04.img and img\dt0f.img, and an EDIT.bin. Works on throwaway copies. */
public class NewTeamTest {
	static int failed;

	static void check(boolean ok, String what) {
		System.out.println((ok ? "OK   " : "FAIL ") + what);
		if (!ok) failed++;
	}

	public static void main(String[] args) throws Exception {
		File game = Files.createTempDirectory("game").toFile();
		new File(game, "img").mkdirs();
		for (String n : new String[] { "dt04.img", "dt0f.img" }) {
			Files.createSymbolicLink(new File(game, "img/" + n).toPath(), new File(args[0], "img/" + n).getAbsoluteFile().toPath());
		}
		new File(game, "kitserver").mkdirs();
		Files.write(new File(game, "kitserver/config.txt").toPath(), "[afs2fs]\nimg.dir = \"root\"\n".getBytes("UTF-8"));
		EditFile file = EditFile.load(new File(args[1]));
		int teams = file.teams.size();
		Team source = null;
		for (int id : NewTeam.databaseIds(game)) {
			Team t = file.teamById.get(id);
			if (t != null && id > 200 && t.kitAdr >= 0 && t.tacticsAdr >= 0 && t.nameAdr >= 0 && (source == null || id > source.id)) source = t;
		}
		int from = source.id, players = source.size();
		int a = NewTeam.create(game, file, source, "Equipo Uno", "uno", 15);
		int b = NewTeam.create(game, file, file.teamById.get(from), "Equipo Dos", "DOS", 15);
		check(b == a + 1, "ids " + a + ", " + b + " copied from " + from);
		check(file.teams.size() == teams + 2, "two more teams");
		check(NewTeam.databaseIds(game).contains(a) && NewTeam.databaseIds(game).contains(b), "both in the database");
		List<Integer> g = GameTable.read(game, false).get(15);
		check(g.get(g.size() - 2) == a && g.get(g.size() - 1) == b, "both at the end of the league");
		file.save(new File(game, "EDIT.bin"), true);
		EditFile again = EditFile.load(new File(game, "EDIT.bin"));
		Team t = again.teamById.get(b);
		check(t != null && t.getName().equals("Equipo Dos") && t.getShortName().equals("DOS"), "name saved");
		check(t.size() == players && t.kitAdr >= 0 && t.tacticsAdr >= 0, players + " players, kits and tactics");
		check(again.teamById.get(from).getName().equals(file.teamById.get(from).getName()), "copied team unchanged");
		if (failed > 0) System.exit(1);
	}
}
