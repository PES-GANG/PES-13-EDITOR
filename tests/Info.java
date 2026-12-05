import editor.*;
import java.io.File;
public class Info {
	public static void main(String[] a) throws Exception {
		EditFile f = EditFile.load(new File(a[0]));
		int named = 0, kits = 0, tac = 0;
		for (Team t : f.teams) { if (t.nameAdr >= 0) named++; if (t.kitAdr >= 0) kits++; if (t.tacticsAdr >= 0) tac++; }
		System.out.println("teams " + f.teams.size() + " named " + named + " kits " + kits + " tactics " + tac + " free " + f.freeAgents().size());
		for (int i = 0; i < 8; i++) { Team t = f.teams.get(i); System.out.println(t.id + " " + t.getName() + " " + t.getShortName() + " n" + t.size()); }
		Team u = null; for (Team t : f.teams) if (t.getName().contains("CHILE")) System.out.println(t.id + " " + t.getName() + " " + t.size());
		String s = "LIONEL MESSI ÑÁ"; byte[] b = EditFile.fitUtf8(s, 45); System.out.println(b.length + " " + new String(b, "UTF-8").equals(s));
	}
}
