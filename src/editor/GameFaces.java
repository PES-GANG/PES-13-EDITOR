package editor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves PES 2013 in-game faces and hairs from dt0c.img, dt0f.img (DLC 6.0) and dt0d.img,
 * checking kitserver afs2fs overrides first (knowledge doc 28 & doc 02).
 *
 * <ul>
 *   <li>Preset faces (byte 218 bit 5 = 1, id at byte 170 bits 0-10):
 *       id 2..2000 -> dt0c.img entry 130 + id; id 2001..2002 -> dt0f.img entry 155 + (id - 2000).</li>
 *   <li>Base build-mode head: id 1 -> dt0c.img entry 131.</li>
 *   <li>Preset hairs (byte 167 bit 6 = 1, id at byte 168 bits 0-10):
 *       id 2..2000 -> dt0c.img entry 4205 + id; id 2001..2002 -> dt0f.img entry 1435 + (id - 2000).</li>
 *   <li>Standard Edit Mode hairs (byte 167 bit 6 = 0):
 *       id 1..400 -> dt0d.img entry 164 + id.</li>
 * </ul>
 */
public class GameFaces {
	public static final int FACE_FIRST = 131;
	public static final int HAIR_FIRST = 4206;
	public static final int PAIRS = 2000;
	public static final int DLC_FACE_FIRST = 156;
	public static final int DLC_HAIR_FIRST = 1436;
	public static final int DLC_PAIRS = 2;
	public static final int STD_HAIR_FIRST = 165;
	public static final int STD_HAIRS = 400;
	public static final int MAX_PRESET_ID = PAIRS + DLC_PAIRS; // 2002

	public static final class EntryRef {
		public final String img;
		public final int entry;

		public EntryRef(String img, int entry) {
			this.img = img;
			this.entry = entry;
		}

		public String toString() {
			return img + " #" + entry;
		}
	}

	public static final class PresetItem {
		public final int id;
		public final String ownerName; // "" when unassigned in EDIT.bin
		public final int ownerHairId; // 0 when unknown/none
		public final boolean ownerHairPreset;
		public final EntryRef faceRef;

		public PresetItem(int id, String ownerName, int ownerHairId, boolean ownerHairPreset, EntryRef faceRef) {
			this.id = id;
			this.ownerName = ownerName;
			this.ownerHairId = ownerHairId;
			this.ownerHairPreset = ownerHairPreset;
			this.faceRef = faceRef;
		}

		public String toString() {
			if (ownerName != null && !ownerName.isEmpty()) {
				return String.format("#%04d  %s  (%s)", id, ownerName, faceRef);
			}
			return String.format("#%04d  (unassigned)  (%s)", id, faceRef);
		}
	}

	private static final Map<String, Afs> afsCache = new HashMap<String, Afs>();

	/** Preset face id (2..2002) or base head (1) -> (img, entry), or null. */
	public static EntryRef faceRef(int faceId, boolean presetFace) {
		if (!presetFace) {
			return faceId == 1 ? new EntryRef("dt0c.img", FACE_FIRST) : null;
		}
		if (faceId >= 1 && faceId <= PAIRS) return new EntryRef("dt0c.img", FACE_FIRST + faceId - 1);
		if (faceId > PAIRS && faceId <= MAX_PRESET_ID) return new EntryRef("dt0f.img", DLC_FACE_FIRST + (faceId - PAIRS - 1));
		return null;
	}

	/** Hair id -> (img, entry), or null. presetHair = byte 167 bit 6. */
	public static EntryRef hairRef(int hairId, boolean presetHair) {
		if (presetHair) {
			if (hairId >= 2 && hairId <= PAIRS) return new EntryRef("dt0c.img", HAIR_FIRST + hairId - 1);
			if (hairId > PAIRS && hairId <= MAX_PRESET_ID) return new EntryRef("dt0f.img", DLC_HAIR_FIRST + (hairId - PAIRS - 1));
		} else {
			if (hairId >= 1 && hairId <= STD_HAIRS) return new EntryRef("dt0d.img", STD_HAIR_FIRST + hairId - 1);
		}
		return null;
	}

	/** Reads raw WESYS bytes for (img, entry), checking afs2fs overrides first. */
	public static byte[] readEntry(File gameFolder, Afs2fs afs2fs, EntryRef ref) throws IOException {
		if (gameFolder == null || ref == null) return null;
		if (afs2fs != null) {
			File ov = afs2fs.override(ref.img, ref.entry);
			if (ov != null && ov.isFile()) return Files.readAllBytes(ov.toPath());
		}
		File imgFile = resolveImgFile(gameFolder, ref.img);
		if (imgFile == null || !imgFile.isFile()) return null;
		Afs afs = cachedAfs(imgFile);
		if (ref.entry < 0 || ref.entry >= afs.count() || afs.size[ref.entry] <= 0) return null;
		return afs.raw(ref.entry);
	}

	private static File resolveImgFile(File gameFolder, String imgName) {
		if ("dt0f.img".equalsIgnoreCase(imgName)) {
			File dlc = new File(UpdaterDialog.dlcDownloadDir(), imgName);
			if (dlc.isFile()) return dlc;
		}
		File f = new File(new File(gameFolder, "img"), imgName);
		return f.isFile() ? f : null;
	}

	private static synchronized Afs cachedAfs(File imgFile) throws IOException {
		String key = imgFile.getAbsolutePath() + "|" + imgFile.lastModified() + "|" + imgFile.length();
		Afs a = afsCache.get(key);
		if (a == null) {
			a = new Afs(imgFile);
			afsCache.put(key, a);
		}
		return a;
	}

	/** Loads and parses a FaceModel from the game's .img / afs2fs, or returns null when unavailable. */
	public static FaceModel load(File gameFolder, Afs2fs afs2fs, EntryRef ref) throws IOException {
		byte[] raw = readEntry(gameFolder, afs2fs, ref);
		if (raw == null || raw.length == 0) return null;
		return FaceModel.parse(raw);
	}

	/**
	 * Builds the catalog of preset faces (ids 2..2002) annotated with the player who owns each face
	 * in EDIT.bin + loaded Copa Libertadores databases (knowledge doc 28).
	 */
	public static List<PresetItem> catalog(EditFile file) {
		Map<Integer, Player> ownerByFace = new HashMap<Integer, Player>();
		if (file != null) {
			scanPlayers(file.players, ownerByFace);
			for (SpecialTeams st : file.libertadoresList) {
				scanPlayers(st.playerList, ownerByFace);
			}
		}
		List<PresetItem> out = new ArrayList<PresetItem>(MAX_PRESET_ID);
		for (int id = 2; id <= MAX_PRESET_ID; id++) {
			EntryRef ref = faceRef(id, true);
			Player owner = ownerByFace.get(id);
			if (owner != null) {
				int hid = owner.get("hairId");
				boolean hp = owner.get("stdHair") == 1;
				out.add(new PresetItem(id, owner.getName(), hid, hp, ref));
			} else {
				out.add(new PresetItem(id, "", id, true, ref));
			}
		}
		return out;
	}

	private static void scanPlayers(List<Player> players, Map<Integer, Player> ownerByFace) {
		if (players == null) return;
		for (Player p : players) {
			String name = p.getName();
			if (name == null || name.trim().isEmpty()) continue;
			boolean presetFace = p.get("stdFace") == 1;
			int fid = p.get("faceId");
			if (presetFace && fid >= 2 && fid <= MAX_PRESET_ID && !ownerByFace.containsKey(fid)) {
				ownerByFace.put(fid, p);
			}
		}
	}
}
