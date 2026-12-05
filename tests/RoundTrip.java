import editor.*;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** java -cp build/classes:tests RoundTrip <EDIT.bin> : load+save unchanged must be byte-identical; then edits survive a reload. */
public class RoundTrip {
	public static void main(String[] a) throws Exception {
		File src = new File(a[0]);
		File tmp = File.createTempFile("edit", ".bin");
		Files.copy(src.toPath(), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		EditFile f = EditFile.load(tmp);
		System.out.println("players " + f.players.size() + " teams " + f.teams.size() + " encrypted " + f.wasEncrypted);
		f.save(tmp, true);
		byte[] o = Files.readAllBytes(src.toPath()), n = Files.readAllBytes(tmp.toPath());
		System.out.println("unchanged save identical: " + Arrays.equals(o, n));
		Player messi = null;
		for (Player p : f.players) if (p.getName().equals("MESSI")) messi = p;
		System.out.println("messi " + messi.getId() + " h" + messi.get("height") + " w" + messi.get("weight") + " age" + messi.get("age") + " att" + messi.get("attack") + " pos " + messi.getPositionName());
		messi.setName("LIONEL MESSI ÑÁ");
		messi.set("attack", 97);
		messi.set("weight", 70);
		messi.setCanPlay(13, true);
		messi.setBit(157, 7, true); // P01
		Team t0 = f.teams.get(0);
		Team club = f.teamOf(messi);
		System.out.println("team0 " + t0.getName() + " size " + t0.size() + "; messi club " + (club == null ? null : club.getName()));
		club.remove(messi);
		int slot = f.teams.get(5).add(messi);
		f.teams.get(5).setLatinNames("EQUIPO DE PRUEBA");
		f.save(tmp, true);
		EditFile g = EditFile.load(tmp);
		Player m2 = g.playerById.get(messi.getId());
		System.out.println("after reload: " + m2.getName() + " att" + m2.get("attack") + " w" + m2.get("weight") + " CF " + m2.canPlay(13) + " P01 " + m2.bit(157, 7)
				+ " team " + g.teamOf(m2).getName() + " slot " + slot + " nameLang0 " + g.teams.get(5).getName(0) + " jp " + g.teams.get(5).getName(5));
		int diff = 0;
		byte[] d1 = Files.readAllBytes(src.toPath()), d2 = Files.readAllBytes(tmp.toPath());
		System.out.println("encrypted file still has magic " + Pes13Crypt.hasMagic(d2) + " plain? " + Pes13Crypt.isPlain(d2));
		tmp.delete();
		for (File b : tmp.getParentFile().listFiles()) if (b.getName().startsWith(tmp.getName() + ".bak")) b.delete();
	}
}
