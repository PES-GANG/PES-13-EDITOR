package editor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Groups of teams (regions and leagues) in the order of the game menus. Read from leagues.txt:
 * a user copy next to the jar or in the user folder wins over the one inside the jar.
 * PES 2013 keeps the real league table inside the game, not in EDIT.bin; this list only orders the editor.
 */
public class Leagues {
	public static final String OTHER = "Other teams", LIBERTADORES = "Copa Libertadores";
	public final Map<String, List<Integer>> groups = new LinkedHashMap<String, List<Integer>>();
	public String source = "built-in";
	/** Group name -> name of the game's own group (GAME_GROUPS), when the group is one of the game's leagues. */
	public final Map<String, String> gameNames = new LinkedHashMap<String, String>();

	public static Leagues load() {
		return load(null);
	}

	/** True for the game's own lists: their club leagues then follow the EDIT.bin structure, as edited here. */
	private boolean followsEditBin;

	/** Names of the 23 groups of the game's league table (dt04.img entry 34), in its order. */
	public static final String[] GAME_GROUPS = { "Europe", "Africa", "North and Central America", "South America",
			"Asia and Oceania", "Classic teams", "Classic teams (2)", "English League", "Ligue 1", "Serie A", "Eredivisie",
			"Liga BBVA", "Liga Portugal", "Brazilian League", "PES League", "D2 League", "Other European teams", "Extra teams",
			"Other Latin American teams", "Master League (hidden)", "Training", "Created players", "Staff" };
	public static final int GAME_TABLE_ENTRY = 34;

	/**
	 * The game's own league table: dt04.img entry 34 (an afs2fs file for it wins), a container whose items
	 * are lists of u16 team ids (0 = empty place). See docs/12. Returns null when it cannot be read.
	 */
	public static Leagues fromGame(File game) {
		if (game == null) return null;
		try {
			Afs2fs fs = new Afs2fs(game);
			File ov = fs.override("dt04.img", GAME_TABLE_ENTRY);
			byte[] raw;
			if (ov != null) raw = java.nio.file.Files.readAllBytes(ov.toPath());
			else {
				File img = new File(new File(game, "img"), "dt04.img");
				if (!img.isFile()) return null;
				raw = new Afs(img).raw(GAME_TABLE_ENTRY);
			}
			TexContainer c = TexContainer.parse(Afs.unpack(raw));
			if (c == null) return null;
			Leagues l = new Leagues();
			for (int k = 0; k < c.count(); k++) {
				byte[] it = c.item(k);
				List<Integer> ids = new ArrayList<Integer>();
				for (int i = 0; i + 1 < it.length; i += 2) {
					int id = Afs.le16(it, i);
					if (id != 0) ids.add(id);
				}
				String name = k < GAME_GROUPS.length ? GAME_GROUPS[k] : "Group " + (k + 1);
				if (l.groups.containsKey(name)) name = name + " (" + (k + 1) + ")";
				l.groups.put(name, ids);
				if (k < GAME_GROUPS.length) l.gameNames.put(name, GAME_GROUPS[k]);
			}
			l.followsEditBin = true;
			l.source = (ov != null ? ov.getPath() : "dt04.img") + " entry " + GAME_TABLE_ENTRY + " (the game's league table)";
			return l;
		} catch (Exception e) {
			return null;
		}
	}

	/** Name of the game's own group (as LeagueData knows it) for a group name; the name itself when unknown. */
	public String gameName(String group) {
		String g = gameNames.get(group);
		return g != null ? g : group;
	}

	/**
	 * The league structure of pesJP.dll patches: Server\Files\leagues\Estructura..txt. Its "[League N] NAME"
	 * sections hold "k=teamId" lines and are what the exhibition team selector shows, with those names
	 * (e.g. [League 16] SKYBET CHAMPIONSHIP is the game's D2 League). League N is group N-1 of the game. See docs/14.
	 */
	public static Leagues fromPatch(File game) {
		if (game == null) return null;
		File f = new File(game, "Server" + File.separator + "Files" + File.separator + "leagues" + File.separator + "Estructura..txt");
		if (!f.isFile()) return null;
		try {
			BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
			Leagues l = new Leagues();
			try {
				List<Integer> cur = null;
				String line;
				java.util.regex.Pattern head = java.util.regex.Pattern.compile("^\\[League\\s+(\\d+)\\]\\s*(.*)$");
				while ((line = r.readLine()) != null) {
					line = line.replace("\uFEFF", "").trim();
					if (line.startsWith("[")) {
						cur = null;
						java.util.regex.Matcher m = head.matcher(line);
						if (!m.matches()) continue;
						int n = Integer.parseInt(m.group(1));
						String game0 = n >= 1 && n <= GAME_GROUPS.length ? GAME_GROUPS[n - 1] : null;
						String name = m.group(2).trim();
						if (name.isEmpty()) name = game0 != null ? game0 : "League " + n;
						if (l.groups.containsKey(name)) name = name + " (" + n + ")";
						cur = new ArrayList<Integer>();
						l.groups.put(name, cur);
						if (game0 != null) l.gameNames.put(name, game0);
					} else if (cur != null) {
						int eq = line.indexOf('=');
						if (eq < 0) continue;
						try {
							int id = Integer.parseInt(line.substring(eq + 1).trim().split("[\\s,]")[0]);
							if (id != 0) cur.add(id);
						} catch (NumberFormatException e) {
							// not a team line
						}
					}
				}
			} finally {
				r.close();
			}
			if (l.groups.isEmpty()) return null;
			l.source = f.getPath() + " (the patch's team selector)";
			return l;
		} catch (IOException e) {
			return null;
		}
	}

	/**
	 * A leagues.txt next to the EDIT.bin (one per patch) wins; then the patch's Estructura..txt (pesJP.dll);
	 * then the game's own table (dt04.img), when the game folder is known; then a leagues.txt next to the jar
	 * or in the user folder; then the built-in one.
	 */
	public static Leagues load(File editFolder, File game) {
		if (editFolder != null && new File(editFolder, "leagues.txt").isFile()) return load(editFolder);
		Leagues p = fromPatch(game);
		if (p != null) return p;
		Leagues g = fromGame(game);
		return g != null ? g : load(editFolder);
	}

	/** A leagues.txt next to the EDIT.bin (one per patch) wins over the one next to the jar and the built-in one. */
	public static Leagues load(File editFolder) {
		Leagues l = new Leagues();
		File[] user = { editFolder == null ? null : new File(editFolder, "leagues.txt"), new File(jarDir(), "leagues.txt"),
				new File(System.getProperty("user.home"), "pes2013editor-leagues.txt") };
		for (File f : user) {
			if (f != null && f.isFile()) {
				try {
					l.read(new FileInputStream(f));
					l.source = f.getPath();
					return l;
				} catch (IOException e) {
					l.groups.clear();
				}
			}
		}
		try {
			InputStream in = Leagues.class.getResourceAsStream("/editor/leagues.txt");
			if (in != null) l.read(in);
			l.followsEditBin = true;
		} catch (IOException e) {
			// no groups
		}
		return l;
	}

	static File jarDir() {
		try {
			File f = new File(Leagues.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return f.isFile() ? f.getParentFile() : f;
		} catch (Exception e) {
			return new File(".");
		}
	}

	private void read(InputStream in) throws IOException {
		BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
		try {
			List<Integer> cur = null;
			String line;
			while ((line = r.readLine()) != null) {
				int h = line.indexOf('#');
				if (h >= 0) line = line.substring(0, h);
				line = line.trim().replace("﻿", "");
				if (line.isEmpty()) continue;
				if (line.startsWith("[") && line.endsWith("]")) {
					cur = new ArrayList<Integer>();
					groups.put(line.substring(1, line.length() - 1).trim(), cur);
				} else if (cur != null) {
					try {
						cur.add(Integer.parseInt(line.split("[\\s,]")[0]));
					} catch (NumberFormatException e) {
						// skip
					}
				}
			}
		} finally {
			r.close();
		}
	}

	/** Group name of every team of the file (teams listed twice keep their first group). */
	public Map<String, List<Team>> arrange(EditFile f) {
		Map<String, List<Team>> out = new LinkedHashMap<String, List<Team>>();
		Set<Integer> placed = new HashSet<Integer>();
		boolean libPlaced = false;
		for (Map.Entry<String, List<Integer>> g : groups.entrySet()) {
			List<Team> ts = new ArrayList<Team>();
			for (int id : idsOf(f, g.getKey(), g.getValue())) {
				Team t = f.teamById.get(id);
				if (t != null && !t.isLibertadores() && !placed.contains(id)) {
					ts.add(t);
					placed.add(id);
				}
			}
			if (!ts.isEmpty()) out.put(g.getKey(), ts);
			if (!libPlaced && "Other Latin American teams".equalsIgnoreCase(gameName(g.getKey()))
					&& !f.libertadoresList.isEmpty()) {
				for (SpecialTeams st : f.libertadoresList) {
					if (!st.teams.isEmpty()) out.put(st.label, new ArrayList<Team>(st.teams));
				}
				libPlaced = true;
			}
		}
		if (!libPlaced && !f.libertadoresList.isEmpty()) {
			for (SpecialTeams st : f.libertadoresList) {
				if (!st.teams.isEmpty()) out.put(st.label, new ArrayList<Team>(st.teams));
			}
		}
		List<Team> rest = new ArrayList<Team>();
		for (Team t : f.teams) {
			if (!t.isLibertadores() && !placed.contains(t.id)) rest.add(t);
		}
		if (!rest.isEmpty()) out.put(OTHER, rest);
		return out;
	}

	private List<Integer> idsOf(EditFile f, String group, List<Integer> listed) {
		if (!followsEditBin) return listed;
		LeagueData data = new LeagueData(f);
		if (!data.hasStructure()) return listed;
		for (int k = 0; k < LeagueData.CLUB_LEAGUES; k++) {
			if (!LeagueData.ENTRIES[k].defaultName.equalsIgnoreCase(gameName(group))) continue;
			List<Integer> ids = data.teamIds(LeagueData.ENTRIES[k]);
			return ids.isEmpty() ? listed : ids;
		}
		return listed;
	}

	public String groupOf(int teamId) {
		for (Map.Entry<String, List<Integer>> g : groups.entrySet()) {
			if (g.getValue().contains(teamId)) return g.getKey();
		}
		return OTHER;
	}

	/** leagues.txt text for a file: the groups with the names the teams have in it, then the teams in no group. */
	public String toText(EditFile f, String from) {
		StringBuilder sb = new StringBuilder("# Team groups for the Teams tab of PES Editor 2013 AIo (made from " + from + ").\r\n"
				+ "# [Group name] then one team ID per line; text after # is ignored. Rename or move groups and teams freely.\r\n\r\n");
		for (Map.Entry<String, List<Team>> g : arrange(f).entrySet()) {
			if (g.getValue().get(0).isLibertadores()) continue;
			sb.append('[').append(g.getKey()).append("]\r\n");
			for (Team t : g.getValue()) sb.append(t.id).append("  # ").append(t.getName()).append("\r\n");
			sb.append("\r\n");
		}
		return sb.toString();
	}
}
