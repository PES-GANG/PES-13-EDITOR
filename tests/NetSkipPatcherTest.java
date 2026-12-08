import editor.NetSkipPatcher;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Tests NetSkipPatcher on a temp copy of pes2013.exe (read-only on real game files). */
public class NetSkipPatcherTest {
	private static void check(boolean cond, String msg) {
		if (!cond) throw new AssertionError("FAIL: " + msg);
		System.out.println("OK   " + msg);
	}

	public static void main(String[] args) throws Exception {
		File origExe = new File("D:\\PES 2013\\pes2013.exe");
		if (origExe.isFile()) {
			File tmpDir = Files.createTempDirectory("netskip-test").toFile();
			File copy = new File(tmpDir, "pes2013.exe");
			try {
				Files.copy(origExe.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
				long origLen = copy.length();
				NetSkipPatcher.Status st1 = NetSkipPatcher.inspect(copy);
				check(st1.validExe && st1.gateCount == 4 && st1.stunCount == 1 && !st1.isPatched(),
						"Unpatched pes2013.exe detected (4 Gate + 1 STUN)");

				int n = NetSkipPatcher.patch(copy);
				check(n == 5, "Patched 5 occurrences");
				check(copy.length() == origLen, "Exact file size preserved (" + origLen + " B)");
				NetSkipPatcher.Status st2 = NetSkipPatcher.inspect(copy);
				check(st2.isPatched() && st2.hasBackup(), "Post-patch status = patched + backup created");

				NetSkipPatcher.restore(copy);
				NetSkipPatcher.Status st3 = NetSkipPatcher.inspect(copy);
				check(st3.gateCount == 4 && st3.stunCount == 1, "Restore reverted all 5 occurrences");
			} finally {
				for (File f : tmpDir.listFiles()) f.delete();
				tmpDir.delete();
			}
		}
		File modExe = new File("D:\\Pro Evolution Soccer 2013 (Modded)\\pes2013.exe");
		if (modExe.isFile()) {
			NetSkipPatcher.Status stm = NetSkipPatcher.inspect(modExe);
			check(stm.isPatched(), "Already-patched modded pes2013.exe detected as patched (0 occurrences)");
		}
	}
}
