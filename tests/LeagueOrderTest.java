import editor.*;
import java.io.File;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.util.Arrays;

/** Synthetic EDIT.bin and game folder (args[0], with img/dt04.img and kitserver/config.txt): no game files needed. */
public class LeagueOrderTest {
	static boolean failed;
	static void check(boolean ok, String msg) {
		System.out.println((ok ? "OK   " : "FAIL ") + msg);
		if (!ok) failed = true;
	}

	public static void main(String[] args) throws Exception {
		Constructor<EditFile> c = EditFile.class.getDeclaredConstructor();
		c.setAccessible(true);
		EditFile f = c.newInstance();
		f.data = new byte[EditFile.EDIT_LENGTH];
		f.put16(LeagueData.STRUCT_OFFSET, 1);
		// every league slot gets its own team; names run backwards so sorting must reverse them
		int slot = 0;
		for (int k = 0; k < LeagueData.CLUB_LEAGUES; k++) {
			LeagueData.Entry e = LeagueData.ENTRIES[k];
			for (int i = 0; i < e.structSize; i++, slot++) {
				int id = 1000 + slot;
				if (k == 8 && i >= 16) id = 199 + i - 16;
				f.put16(LeagueData.STRUCT_OFFSET + (e.structStart + i) * 2, id);
				int sq = EditFile.SQUADS + slot * EditFile.SQUAD_SIZE;
				f.put16(sq, id);
				int na = EditFile.TEAM_NAMES + slot * EditFile.TEAM_NAMES_SIZE;
				f.put16(na + 1444, id);
				f.putUtf8(na, EditFile.NAME_LEN, String.format("Club %04d", 9999 - slot));
			}
		}
		f.index();
		LeagueData d = new LeagueData(f);
		LeagueData.Entry first = LeagueData.ENTRIES[0];
		d.moveTeam(first, 0, 3);
		check(d.teamIds(first).subList(0, 4).equals(Arrays.asList(1001, 1002, 1003, 1000)), "move shifts the clubs between");
		d.moveTeam(first, 3, 0);
		check(d.teamIds(first).get(0) == 1000 && d.teamIds(first).get(3) == 1003, "move back restores");
		check(d.sortByName(first) && d.teamIds(first).get(0) == 1019 && d.teamIds(first).get(19) == 1000, "sorted by name");
		check(!d.sortByName(first), "already sorted");
		LeagueData.Entry we = LeagueData.ENTRIES[8];
		d.sortByName(we);
		check(d.teamIdAt(we, 16) == 199 && d.teamIdAt(we, 17) == 200, "PES/WE United keep their places");

		Leagues l = Leagues.load((File) null);
		check(l.arrange(f).get("English League").get(0).id == 1019, "Teams list follows the EDIT.bin order");

		File game = new File(args[0]);
		d.writeSelectionMenu(game);
		Leagues g = Leagues.fromGame(game);
		check(g.groups.get("English League").equals(d.teamIds(first)), "team selection table has the new order");
		check(g.groups.get("D2 League").equals(d.teamIds(we)), "WE League order written");
		check(g.groups.get("Europe").equals(Arrays.asList(7, 8)), "other groups untouched");
		d.setTeamIdAt(first, 0, 5555);
		try {
			d.writeSelectionMenu(game);
			check(false, "different clubs are refused");
		} catch (java.io.IOException e) {
			check(true, "different clubs are refused");
		}
		if (failed) System.exit(1);
	}
}
