package editor;

import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Writes every player with all known fields (UTF-8 with BOM, so Excel shows accents). */
public final class CsvExport {
	private CsvExport() {
	}

	public static void write(EditFile f, File out) throws IOException {
		PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8));
		try {
			w.print('﻿');
			StringBuilder h = new StringBuilder("ID;Name;Shirt name;Team;Nationality");
			for (String k : PlayerFields.ALL.keySet()) h.append(';').append(PlayerFields.ALL.get(k).label);
			for (String pos : PlayerFields.POSITIONS) h.append(';').append(pos);
			for (int i = 0; i < PlayerFields.P_NAMES.length; i++) h.append(";P").append(String.format("%02d", i + 1));
			for (int i = 0; i < PlayerFields.S_NAMES.length; i++) h.append(";S").append(String.format("%02d", i + 1));
			w.println(h);
			for (Player p : f.players) {
				StringBuilder r = new StringBuilder();
				r.append(p.getId()).append(';').append(q(p.getName())).append(';').append(q(p.getShirtName()));
				List<Team> ts = f.teamsOf(p);
				StringBuilder tn = new StringBuilder();
				for (Team t : ts) {
					if (tn.length() > 0) tn.append(" / ");
					tn.append(t.getName());
				}
				r.append(';').append(q(tn.toString())).append(';').append(q(f.nationName(p.get("nation"))));
				for (String k : PlayerFields.ALL.keySet()) r.append(';').append(p.get(k));
				for (int i = 0; i < PlayerFields.POSITIONS.length; i++) r.append(';').append(p.canPlay(i) ? 1 : 0);
				for (int[] b : PlayerFields.P_BITS) r.append(';').append(p.bit(b[0], b[1]) ? 1 : 0);
				for (int[] b : PlayerFields.S_BITS) r.append(';').append(p.bit(b[0], b[1]) ? 1 : 0);
				w.println(r);
			}
		} finally {
			w.close();
		}
	}

	private static String q(String s) {
		return "\"" + s.replace("\"", "\"\"") + "\"";
	}
}
