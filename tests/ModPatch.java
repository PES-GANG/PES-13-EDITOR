import editor.*;
import java.io.File;
import java.util.*;

/** java -cp build/classes:build/tests ModPatch <EDIT.bin of a patch, with leagues.txt next to it> : copies of the formation are kept apart. */
public class ModPatch {
	public static void main(String[] a) throws Exception {
		EditFile f = EditFile.load(new File(a[0]));
		Leagues l = Leagues.load(f.file.getParentFile());
		Map<String, List<Team>> g = l.arrange(f);
		int n = 0; for (List<Team> x : g.values()) n += x.size();
		System.out.println("leagues from " + l.source + ": " + g.size() + " groups, " + n + "/" + f.teams.size() + " teams; Bundesliga " + g.get("Bundesliga").size());
		Team ire = f.teamById.get(1);
		Tactics t = new Tactics(ire);
		String[] shapes = new String[4];
		for (int k = 0; k < 4; k++) { t.setCopy(k); shapes[k] = t.shape(); }
		System.out.println("Ireland copies " + Arrays.toString(shapes) + " equal " + t.copiesEqual());
		byte[] before = f.data.clone();
		t.setCopy(0);
		t.setPosition(5, 20, 50);
		t.setPosition(5, 6);
		t.setSlider(3, 90);
		int outside = 0;
		for (int i = 0; i < before.length; i++) if (before[i] != f.data[i]) {
			int rel = i - ire.tacticsAdr - Tactics.BLOCK;
			if (rel < 0 || rel >= Tactics.BLOCK_SIZE) outside++;
		}
		System.out.println("edit of copy 1 changed bytes outside copy 1: " + outside + (outside == 0 ? "  OK" : "  FAIL"));
		t.copyToOtherCopies();
		System.out.println("after 'copy to the other 3': equal " + t.copiesEqual());
		int lane = 0, roles = 0;
		for (Team x : f.teams) if (x.tacticsAdr >= 0) { Tactics y = new Tactics(x); for (int i = 1; i < 11; i++) { roles++; if (Tactics.positionOf(y.role(i)) >= 0) lane++; } }
		System.out.println("role codes read: " + lane + "/" + roles);
	}
}
