package editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Patches {@code pes2013.exe} to skip the startup network check timeout by zeroing the two
 * Konami {@code winning-eleven.net} hostnames in {@code .rdata} (knowledge doc 30).
 * Keeps the exact file size and creates an automatic backup before patching.
 */
public final class NetSkipPatcher {
	public static final String GATE_DOMAIN = "pes13-pc-gate.winning-eleven.net";
	public static final String STUN_DOMAIN = "pes13pcstun-e.winning-eleven.net";
	private static final byte[] GATE_BYTES = GATE_DOMAIN.getBytes(StandardCharsets.US_ASCII);
	private static final byte[] STUN_BYTES = STUN_DOMAIN.getBytes(StandardCharsets.US_ASCII);

	public static final class Status {
		public final boolean validExe;
		public final int gateCount;
		public final int stunCount;
		public final File backupFile;

		Status(boolean validExe, int gateCount, int stunCount, File backupFile) {
			this.validExe = validExe;
			this.gateCount = gateCount;
			this.stunCount = stunCount;
			this.backupFile = backupFile;
		}

		public int total() {
			return gateCount + stunCount;
		}

		public boolean isPatched() {
			return validExe && total() == 0;
		}

		public boolean hasBackup() {
			return backupFile != null && backupFile.isFile();
		}
	}

	private NetSkipPatcher() {
	}

	public static File backupFileFor(File exe) {
		return new File(exe.getParentFile(), exe.getName() + ".net-orig.bak");
	}

	public static Status inspect(File exe) throws IOException {
		if (exe == null || !exe.isFile()) return new Status(false, 0, 0, null);
		byte[] b = Files.readAllBytes(exe.toPath());
		if (b.length < 64 || b[0] != 'M' || b[1] != 'Z') return new Status(false, 0, 0, null);
		int g = countOccurrences(b, GATE_BYTES);
		int s = countOccurrences(b, STUN_BYTES);
		return new Status(true, g, s, backupFileFor(exe));
	}

	/**
	 * Zeros all occurrences of the Gate and STUN domains in {@code exe}, keeping exact file size.
	 * Creates a one-time backup {@code <exe>.net-orig.bak} before modifying.
	 *
	 * @return number of occurrences zeroed (expected 5 on unpatched pes2013.exe).
	 */
	public static int patch(File exe) throws IOException {
		if (exe == null || !exe.isFile()) throw new IOException("Executable file not found.");
		byte[] b = Files.readAllBytes(exe.toPath());
		if (b.length < 64 || b[0] != 'M' || b[1] != 'Z') throw new IOException("Not a valid Windows executable (.exe).");
		int n = zeroOccurrences(b, GATE_BYTES) + zeroOccurrences(b, STUN_BYTES);
		if (n == 0) return 0;
		File bak = backupFileFor(exe);
		if (!bak.exists()) {
			Files.copy(exe.toPath(), bak.toPath());
		}
		Files.write(exe.toPath(), b);
		return n;
	}

	/** Restores the original executable from {@code <exe>.net-orig.bak}. */
	public static void restore(File exe) throws IOException {
		File bak = backupFileFor(exe);
		if (!bak.isFile()) throw new IOException("Backup file not found: " + bak.getPath());
		Files.copy(bak.toPath(), exe.toPath(), StandardCopyOption.REPLACE_EXISTING);
	}

	private static int countOccurrences(byte[] data, byte[] needle) {
		int count = 0;
		for (int i = 0; i <= data.length - needle.length; i++) {
			if (matches(data, i, needle)) {
				count++;
				i += needle.length - 1;
			}
		}
		return count;
	}

	private static int zeroOccurrences(byte[] data, byte[] needle) {
		int count = 0;
		for (int i = 0; i <= data.length - needle.length; i++) {
			if (matches(data, i, needle)) {
				for (int j = 0; j < needle.length; j++) data[i + j] = 0;
				count++;
				i += needle.length - 1;
			}
		}
		return count;
	}

	private static boolean matches(byte[] data, int off, byte[] needle) {
		for (int j = 0; j < needle.length; j++) {
			if (data[off + j] != needle[j]) return false;
		}
		return true;
	}

	/** Tools > Skip network check (pes2013.exe)... */
	public static void show(final Editor owner) {
		final JDialog d = new JDialog(owner, "Skip network check (pes2013.exe)", true);
		File game = owner.gameFolder(false);
		File defExe = game != null ? new File(game, "pes2013.exe") : null;
		final JTextField pathField = new JTextField(defExe != null && defExe.isFile() ? defExe.getPath() : "", 38);
		final JLabel statusLabel = new JLabel(" ");
		final JButton patchBtn = new JButton("Patch pes2013.exe");
		final JButton restoreBtn = new JButton("Restore backup");

		final Runnable refresh = new Runnable() {
			public void run() {
				String s = pathField.getText().trim();
				if (s.isEmpty()) {
					statusLabel.setText("Choose pes2013.exe to inspect.");
					patchBtn.setEnabled(false);
					restoreBtn.setEnabled(false);
					return;
				}
				try {
					Status st = inspect(new File(s));
					if (!st.validExe) {
						statusLabel.setText("Not a valid Windows .exe file.");
						patchBtn.setEnabled(false);
						restoreBtn.setEnabled(false);
					} else if (st.isPatched()) {
						statusLabel.setText("Patched: 0 winning-eleven.net domains found (startup network check skipped).");
						patchBtn.setEnabled(false);
						restoreBtn.setEnabled(st.hasBackup());
					} else {
						statusLabel.setText("Unpatched: found " + st.gateCount + "x Gate + " + st.stunCount
								+ "x STUN domain(s) (" + st.total() + " total). Ready to patch.");
						patchBtn.setEnabled(true);
						restoreBtn.setEnabled(st.hasBackup());
					}
				} catch (IOException ex) {
					statusLabel.setText("Error: " + ex.getMessage());
					patchBtn.setEnabled(false);
					restoreBtn.setEnabled(false);
				}
			}
		};

		JButton browse = new JButton("Browse...");
		browse.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File cur = new File(pathField.getText().trim());
				JFileChooser fc = new JFileChooser(cur.getParentFile() != null && cur.getParentFile().isDirectory()
						? cur.getParentFile() : owner.gameFolder(false));
				fc.setDialogTitle("Select pes2013.exe");
				fc.setFileFilter(new FileNameExtensionFilter("PES 2013 executable (*.exe)", "exe"));
				if (fc.showOpenDialog(d) == JFileChooser.APPROVE_OPTION) {
					pathField.setText(fc.getSelectedFile().getPath());
					refresh.run();
				}
			}
		});

		patchBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File exe = new File(pathField.getText().trim());
				try {
					int n = patch(exe);
					refresh.run();
					JOptionPane.showMessageDialog(d,
							"Patched " + exe.getName() + " (" + n + " domain occurrence(s) zeroed, exact size preserved).\n"
									+ "Original backup saved at:\n" + backupFileFor(exe).getPath(),
							"Skip network check", JOptionPane.INFORMATION_MESSAGE);
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, "Could not patch executable:\n" + ex.getMessage(),
							"Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		});

		restoreBtn.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File exe = new File(pathField.getText().trim());
				if (JOptionPane.showConfirmDialog(d, "Restore " + exe.getName() + " from its backup?",
						"Restore backup", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
				try {
					restore(exe);
					refresh.run();
					JOptionPane.showMessageDialog(d, "Restored " + exe.getName() + " from backup.",
							"Skip network check", JOptionPane.INFORMATION_MESSAGE);
				} catch (IOException ex) {
					JOptionPane.showMessageDialog(d, "Could not restore backup:\n" + ex.getMessage(),
							"Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		});

		JButton close = new JButton("Close");
		close.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.dispose();
			}
		});

		JPanel form = new JPanel(new GridBagLayout());
		form.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;

		c.gridx = 0; c.gridy = 0; c.gridwidth = 3;
		form.add(new JLabel("<html><body style='width:480px'>"
				+ "Zeros the Konami Gate &amp; STUN hostnames (<tt>pes13-pc-gate.winning-eleven.net</tt> and "
				+ "<tt>pes13pcstun-e.winning-eleven.net</tt>) inside <tt>pes2013.exe</tt> so the game stops "
				+ "waiting for offline Konami servers on startup. Works on any version (1.00–1.04) and saves an automatic backup."
				+ "</body></html>"), c);

		c.gridy = 1; c.gridwidth = 1;
		form.add(new JLabel("Executable:"), c);
		c.gridx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
		form.add(pathField, c);
		c.gridx = 2; c.fill = GridBagConstraints.NONE; c.weightx = 0;
		form.add(browse, c);

		c.gridx = 0; c.gridy = 2; c.gridwidth = 3;
		form.add(statusLabel, c);

		JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		btns.add(patchBtn);
		btns.add(restoreBtn);
		btns.add(close);

		d.getContentPane().add(form, BorderLayout.CENTER);
		d.getContentPane().add(btns, BorderLayout.SOUTH);
		refresh.run();
		d.pack();
		d.setLocationRelativeTo(owner);
		d.setVisible(true);
	}
}
