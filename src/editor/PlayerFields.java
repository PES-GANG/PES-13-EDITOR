package editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every known field of the 228-byte player record (docs/02-edit-bin-secciones-y-jugadores.md). */
public final class PlayerFields {
	public static final String[] POSITIONS = { "GK", "CWP", "CB", "LB", "RB", "DMF", "CMF", "LMF", "RMF", "AMF",
			"LWF", "RWF", "SS", "CF" };
	/** Byte (rel.) whose bit 7 says the player can play that position, in POSITIONS order. */
	public static final int[] POSITION_BYTE = { 122, 123, 124, 135, 136, 126, 128, 137, 138, 130, 140, 142, 132,
			133 };

	public static final String[] P_NAMES = { "Classic No.10", "Anchor Man", "Trickster", "Darting Run", "Mazing Run",
			"Pinpoint Pass", "Early Cross", "Box to Box", "Cut Back Pass", "Incisive Run", "Long Ranger", "Enforcer",
			"Goal Poacher", "Dummy Runner", "Free Roaming", "Extra Attacker", "Chasing Back", "Talisman",
			"Fox in the Box", "Track Back", "Offensive Fullback", "180 Drag", "Flick (Sombrero)" };
	public static final String[] S_NAMES = { "Weighted Pass", "Double Touch", "Run Around", "PK Taker",
			"1-touch play", "Outside Curve", "Lunging Tackle", "Diving Header", "Covering", "GK Long Throw",
			"Penalty Saver", "1-on-1 Keeper", "Long Throw", "Speed Merchant", "Shoulder Feint Skills",
			"Roulette Skills", "Flip Flap Skills", "Turning Skills", "Scissors Skills", "Flicking Skills", "S21",
			"S22", "S23", "S24", "S25", "Jumping Volley", "Scissor Kick", "Knuckle Shot", "Heel Flick" };
	public static final String[] H_NAMES = { "Attack Minded", "Defence Master" };

	/** {byte, bit} of S01..S29. */
	public static final int[][] S_BITS = { { 139, 7 }, { 141, 7 }, { 143, 7 }, { 134, 7 }, { 150, 0 }, { 150, 1 },
			{ 150, 2 }, { 150, 3 }, { 150, 4 }, { 150, 5 }, { 150, 6 }, { 150, 7 }, { 152, 7 }, { 162, 0 },
			{ 157, 3 }, { 155, 2 }, { 153, 7 }, { 155, 7 }, { 156, 0 }, { 156, 1 }, { 157, 4 }, { 162, 4 },
			{ 151, 7 }, { 155, 1 }, { 153, 6 }, { 127, 7 }, { 129, 7 }, { 125, 7 }, { 131, 7 } };
	/** {byte, bit} of P01..P23. */
	public static final int[][] P_BITS = { { 157, 7 }, { 158, 0 }, { 158, 1 }, { 158, 2 }, { 158, 3 }, { 158, 4 },
			{ 158, 5 }, { 158, 6 }, { 158, 7 }, { 159, 0 }, { 159, 1 }, { 159, 2 }, { 159, 3 }, { 159, 4 },
			{ 159, 5 }, { 159, 6 }, { 159, 7 }, { 161, 0 }, { 161, 1 }, { 145, 7 }, { 144, 7 }, { 147, 7 },
			{ 146, 7 } };
	public static final int[][] H_BITS = { { 157, 5 }, { 157, 6 } };

	/** The 26 abilities, in record order (bytes 122..147). */
	public static final List<Field> ABILITIES = new ArrayList<Field>();
	public static final Map<String, Field> ALL = new LinkedHashMap<String, Field>();

	private static void ab(String key, String label, int off) {
		Field f = new Field(key, label, off, 0, 7, 0, 1, 99);
		ABILITIES.add(f);
		ALL.put(key, f);
	}

	private static Field f(String key, String label, int off, int shift, int bits, int add, int min, int max) {
		Field x = new Field(key, label, off, shift, bits, add, min, max);
		ALL.put(key, x);
		return x;
	}

	private static Field s4(String key, String label, int off, int shift) {
		Field x = new Field(key, label, off, shift, 4, 0, -7, 7, true);
		ALL.put(key, x);
		return x;
	}

	static {
		ab("attack", "Attack", 122);
		ab("defence", "Defence", 123);
		ab("balance", "Body balance", 124);
		ab("stamina", "Stamina", 125);
		ab("topSpeed", "Top speed", 126);
		ALL.put("defAware", new Field("defAware", "DEF awareness", 127, 0, 2, 1, 1, 3));
		ABILITIES.add(ALL.get("defAware"));
		ab("response", "Responsiveness", 128);
		ab("agility", "Explosive power", 129);
		ab("dribAcc", "Dribble accuracy", 130);
		ab("dribSpeed", "Dribble speed", 131);
		ab("sPassAcc", "Short pass accuracy", 132);
		ab("sPassSpeed", "Short pass speed", 133);
		ab("lPassAcc", "Long pass accuracy", 134);
		ab("lPassSpeed", "Long pass speed", 135);
		ab("shotAcc", "Shot accuracy", 136);
		ab("shotPower", "Shot power", 137);
		ALL.put("tactAware", new Field("tactAware", "Tactical awareness", 138, 0, 7, 0, 0, 99));
		ABILITIES.add(ALL.get("tactAware"));
		ab("fkAcc", "Free kick accuracy", 139);
		ab("swerve", "Swerve", 140);
		ab("header", "Header accuracy", 141);
		ab("jump", "Jump", 142);
		ab("teamwork", "Teamwork", 143);
		ab("technique", "Technique", 144);
		ALL.put("atkAware", new Field("atkAware", "ATK awareness", 145, 0, 2, 1, 1, 3));
		ABILITIES.add(ALL.get("atkAware"));
		ab("mentality", "Mentality", 146);
		ab("gk", "Goalkeeping skills", 147);

		f("foot", "Stronger foot", 120, 0, 1, 0, 0, 1);
		f("fkStyle", "Free kick style", 120, 1, 4, 1, 1, 16);
		f("pkStyle", "Penalty style", 120, 5, 3, 1, 1, 8);
		f("dribStyle", "Dribble style", 121, 0, 2, 1, 1, 4);
		f("dropStyle", "Drop kick style", 121, 2, 2, 1, 1, 4);
		f("regPos", "Registered position", 121, 4, 4, 0, 0, 13);
		f("wfFreq", "Weak foot usage", 148, 3, 3, 1, 1, 8);
		f("injury", "Injury tolerance", 148, 6, 2, 0, 0, 2);
		f("form", "Form", 149, 0, 3, 1, 1, 8);
		f("wfAcc", "Weak foot accuracy", 149, 3, 3, 1, 1, 8);
		f("favSide", "Favoured side", 149, 6, 2, 0, 0, 2);
		f("celeb1", "Goal celebration 1", 151, 0, 7, 0, 0, 127);
		f("celeb2", "Goal celebration 2", 152, 0, 7, 0, 0, 127);
		f("weight", "Weight", 164, 7, 7, 0, 30, 127);
		f("longShirt", "Long-sleeved shirt", 164, 15, 1, 0, 0, 1);
		f("eyesDark", "Eye brightness", 164, 5, 1, 0, 0, 1);
		f("eyeColor", "Iris colour", 166, 0, 4, 0, 0, 15);
		s4("headWidth", "Head width", 166, 4);
		f("stdHair", "Preset hair (special)", 167, 6, 1, 0, 0, 1);
		f("hairId", "Hair ID", 168, 0, 11, 0, 0, 2047);
		f("faceId", "Face ID", 168, 16, 11, 0, 0, 2047);
		f("gloves", "Gloves", 172, 7, 1, 0, 0, 1);
		f("underColor", "Undershorts colour", 173, 4, 3, 0, 0, 7);
		f("hairR", "Hair colour R", 174, 7, 6, 0, 0, 63);
		f("undershorts", "Undershorts", 174, 13, 1, 0, 0, 1);
		f("sleeves", "Sleeves", 174, 14, 2, 0, 0, 2);
		f("rWristCol", "Right wristband colour", 177, 0, 3, 0, 0, 7);
		f("hairG", "Hair colour G", 178, 3, 6, 0, 0, 63);
		f("hairB", "Hair colour B", 180, 4, 6, 0, 0, 63);
		f("skin", "Skin colour", 187, 5, 3, 0, 0, 7);
		f("lWristCol", "Left wristband colour", 193, 2, 3, 0, 0, 7);
		f("rBraceCol", "Right bracelet colour", 194, 1, 3, 0, 0, 7);
		f("rWrist", "Right wristband", 196, 0, 1, 0, 0, 1);
		f("lWrist", "Left wristband", 197, 5, 1, 0, 0, 1);
		f("rBrace", "Right bracelet", 199, 2, 1, 0, 0, 1);
		f("stripFit", "Strip fit (tight)", 199, 7, 1, 0, 0, 1);
		f("lBrace", "Left bracelet", 201, 0, 1, 0, 0, 1);
		f("lBraceCol", "Left bracelet colour", 201, 5, 3, 0, 0, 7);
		f("inners", "Long-sleeved inners", 204, 0, 1, 0, 0, 1);
		f("tape", "Tape", 204, 1, 1, 0, 0, 1);
		f("boots", "Boots", 205, 0, 8, 0, 0, 255);
		s4("neckWidth", "Neck size", 206, 4);
		s4("neckLength", "Neck length", 207, 0);
		s4("chest", "Chest", 207, 4);
		s4("arm", "Arm size", 208, 0);
		s4("waist", "Waist size", 208, 4);
		s4("thigh", "Thigh size", 209, 0);
		s4("calf", "Calf size", 209, 4);
		s4("legLength", "Leg length", 210, 0);
		s4("shoulderH", "Shoulder height", 210, 4);
		s4("shoulderW", "Shoulder width", 211, 0);
		s4("headLength", "Head length", 211, 4);
		s4("headDepth", "Head depth", 212, 0);
		f("shortSocks", "Short socks", 213, 4, 1, 0, 0, 1);
		f("nation", "Nationality", 216, 0, 12, 0, 0, 4095);
		f("cap", "Cap (goalkeeper)", 217, 6, 1, 0, 0, 1);
		f("age", "Age", 218, 0, 5, 15, 15, 46);
		f("stdFace", "Preset face (special)", 218, 5, 1, 0, 0, 1);
		f("height", "Height", 224, 0, 8, 148, 148, 211);
	}

	private PlayerFields() {
	}

	public static Field get(String key) {
		Field x = ALL.get(key);
		if (x == null) throw new IllegalArgumentException(key);
		return x;
	}
}
