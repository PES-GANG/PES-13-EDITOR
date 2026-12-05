import editor.*;
import java.io.File;
public class Find {
	public static void main(String[] a) throws Exception {
		EditFile f = EditFile.load(new File(a[0]));
		System.out.println("players " + f.players.size() + " teams " + f.teams.size() + " encrypted " + f.wasEncrypted);
		for (Player p : f.players) {
			String n = p.getName().toUpperCase();
			if (n.contains(a[1])) {
				StringBuilder sb = new StringBuilder();
				for (Team t : f.teamsOf(p)) sb.append(t.id).append(':').append(t.getName()).append(' ');
				System.out.println(p.index + " id" + p.getId() + " " + p.getName() + " / " + p.getShirtName() + " pos " + p.getPositionName() + " age " + p.get("age") + " teams " + sb);
				StringBuilder h = new StringBuilder();
				for (int i = 148; i < 228; i++) h.append(String.format("%02x ", f.u8(p.adr + i)));
				System.out.println("  148..227: " + h);
			}
		}
	}
}
