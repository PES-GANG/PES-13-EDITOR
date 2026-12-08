package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A PES 2013 face or hair .bin: read and draw (knowledge doc 28). WESYS container with 3 items: KTMDL near model,
 * KTMDL far model and a WE00 holding a DDS texture. Meshes are triangle strips; position is float3 at 0.
 */
public class FaceModel {
	static class Mesh {
		float[] x, y, z, u, v;
		int[] tri; // 3 vertex indices per triangle
		boolean eyes; // negative U: the game's shared eye texture, drawn plain here
	}

	final List<Mesh> meshes = new ArrayList<Mesh>();
	int[] tex;
	int texW, texH;

	public static FaceModel load(File f) throws IOException {
		return parse(Files.readAllBytes(f.toPath()));
	}

	public static FaceModel parse(byte[] bin) throws IOException {
		try {
			TexContainer c = TexContainer.parse(Afs.unpack(bin));
			if (c == null || c.count() != 3) throw new IOException("Not a PES 2013 face/hair file.");
			FaceModel m = new FaceModel();
			m.readModel(c.item(0));
			m.readTexture(c.item(2));
			return m;
		} catch (RuntimeException e) {
			throw new IOException("Damaged or foreign face/hair file.", e);
		}
	}

	private static float f32(byte[] b, int a) {
		return Float.intBitsToFloat(Afs.le32(b, a));
	}

	private void readModel(byte[] b) throws IOException {
		if (b.length < 0x38 || !"KTMDL".equals(new String(b, 0, 5, "US-ASCII"))) throw new IOException("Not a KTMDL model.");
		int n = Afs.le32(b, 0x30), table = Afs.le32(b, 0x34);
		for (int k = 0; k < n / 2; k++) {
			int vr = table + 64 * k, ir = vr + 32;
			int off = vr + Afs.le32(b, vr), count = Afs.le32(b, vr + 4);
			int stride = b[vr + 9] & 255, elements = b[vr + 10] & 255, decl = vr + Afs.le32(b, vr + 12);
			int uvAt = -1;
			for (int e = 0; e < elements && uvAt < 0; e++) {
				if ((b[decl + 4 * e + 3] & 255) == 0x16) uvAt = b[decl + 4 * e + 1] & 255;
			}
			Mesh m = new Mesh();
			m.x = new float[count];
			m.y = new float[count];
			m.z = new float[count];
			m.u = new float[count];
			m.v = new float[count];
			float maxU = -1e9f;
			for (int i = 0; i < count; i++) {
				int a = off + i * stride;
				m.x[i] = f32(b, a);
				m.y[i] = f32(b, a + 4);
				m.z[i] = f32(b, a + 8);
				if (uvAt >= 0) {
					m.u[i] = f32(b, a + uvAt);
					m.v[i] = f32(b, a + uvAt + 4);
				}
				maxU = Math.max(maxU, m.u[i]);
			}
			m.eyes = maxU < 0;
			int io = ir + Afs.le32(b, ir), ic = Afs.le32(b, ir + 4);
			int[] tri = new int[Math.max(0, ic - 2) * 3];
			int t = 0;
			for (int i = 0; i + 2 < ic; i++) {
				int p = Afs.le16(b, io + 2 * i), q = Afs.le16(b, io + 2 * i + 2), r = Afs.le16(b, io + 2 * i + 4);
				if (p == q || q == r || p == r) continue;
				tri[t++] = p;
				tri[t++] = q;
				tri[t++] = r;
			}
			m.tri = Arrays.copyOf(tri, t);
			meshes.add(m);
		}
	}

	/** WE00 (16 byte header) + DDS in DXT1, DXT3 or DXT5. */
	private void readTexture(byte[] t) throws IOException {
		if (t.length < 144 || !"DDS ".equals(new String(t, 16, 4, "US-ASCII"))) throw new IOException("No DDS texture.");
		texH = Afs.le32(t, 16 + 12);
		texW = Afs.le32(t, 16 + 16);
		String four = new String(t, 16 + 84, 4, "US-ASCII");
		boolean dxt1 = four.equals("DXT1"), dxt5 = four.equals("DXT5"), dxt3 = four.equals("DXT3");
		if (!dxt1 && !dxt5 && !dxt3) throw new IOException("Unsupported texture " + four);
		tex = new int[texW * texH];
		int a = 16 + 128;
		for (int by = 0; by < texH; by += 4) {
			for (int bx = 0; bx < texW; bx += 4) {
				int[] alpha = new int[16];
				Arrays.fill(alpha, 255);
				if (dxt3) {
					for (int i = 0; i < 16; i++) alpha[i] = ((t[a + i / 2] >> (4 * (i & 1))) & 15) * 17;
					a += 8;
				} else if (dxt5) {
					int a0 = t[a] & 255, a1 = t[a + 1] & 255;
					long bits = 0;
					for (int i = 0; i < 6; i++) bits |= (long) (t[a + 2 + i] & 255) << (8 * i);
					for (int i = 0; i < 16; i++) {
						int code = (int) (bits >> (3 * i)) & 7;
						if (code == 0) alpha[i] = a0;
						else if (code == 1) alpha[i] = a1;
						else if (a0 > a1) alpha[i] = ((8 - code) * a0 + (code - 1) * a1) / 7;
						else if (code < 6) alpha[i] = ((6 - code) * a0 + (code - 1) * a1) / 5;
						else alpha[i] = code == 6 ? 0 : 255;
					}
					a += 8;
				}
				int c0 = Afs.le16(t, a), c1 = Afs.le16(t, a + 2), idx = Afs.le32(t, a + 4);
				a += 8;
				int[] col = { rgb(c0), rgb(c1), 0, 0 };
				boolean four4 = !dxt1 || c0 > c1;
				col[2] = four4 ? mix(col[0], col[1], 2, 1) : mix(col[0], col[1], 1, 1);
				col[3] = four4 ? mix(col[0], col[1], 1, 2) : 0;
				for (int i = 0; i < 16; i++) {
					int x = bx + (i & 3), y = by + i / 4, code = (idx >>> (2 * i)) & 3;
					if (x < texW && y < texH) tex[y * texW + x] = (!four4 && code == 3) ? 0 : (alpha[i] << 24) | col[code];
				}
			}
		}
	}

	private static int rgb(int c) {
		int r = c >> 11 & 31, g = c >> 5 & 63, b = c & 31;
		return (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
	}

	private static int mix(int a, int b, int wa, int wb) {
		int out = 0;
		for (int s = 0; s <= 16; s += 8) out |= (((a >> s & 255) * wa + (b >> s & 255) * wb) / (wa + wb)) << s;
		return out;
	}

	/** Draws the parts (face, hair; nulls are skipped) turned by yaw degrees. */
	public static BufferedImage render(int size, double yaw, FaceModel... parts) {
		int[] img = new int[size * size];
		float[] depth = new float[size * size];
		Arrays.fill(img, 0xFF3C4048);
		Arrays.fill(depth, -1e9f);
		double cos = Math.cos(Math.toRadians(yaw)), sin = Math.sin(Math.toRadians(yaw));
		float scale = size / 0.30f;
		for (FaceModel part : parts) {
			if (part == null) continue;
			for (Mesh m : part.meshes) {
				int n = m.x.length;
				float[] sx = new float[n], sy = new float[n], sz = new float[n];
				for (int i = 0; i < n; i++) {
					sx[i] = size / 2f + (float) (m.x[i] * cos + m.z[i] * sin) * scale;
					sy[i] = size / 2f - (m.y[i] - 0.035f) * scale;
					sz[i] = (float) (-m.x[i] * sin + m.z[i] * cos);
				}
				for (int k = 0; k < m.tri.length; k += 3) {
					int a = m.tri[k], b = m.tri[k + 1], c = m.tri[k + 2];
					float d = (sy[b] - sy[c]) * (sx[a] - sx[c]) + (sx[c] - sx[b]) * (sy[a] - sy[c]);
					if (Math.abs(d) < 1e-6f) continue;
					int x0 = Math.max(0, (int) Math.min(sx[a], Math.min(sx[b], sx[c])));
					int x1 = Math.min(size, (int) Math.max(sx[a], Math.max(sx[b], sx[c])) + 2);
					int y0 = Math.max(0, (int) Math.min(sy[a], Math.min(sy[b], sy[c])));
					int y1 = Math.min(size, (int) Math.max(sy[a], Math.max(sy[b], sy[c])) + 2);
					for (int y = y0; y < y1; y++) {
						for (int x = x0; x < x1; x++) {
							float px = x + 0.5f - sx[c], py = y + 0.5f - sy[c];
							float w0 = ((sy[b] - sy[c]) * px + (sx[c] - sx[b]) * py) / d;
							float w1 = ((sy[c] - sy[a]) * px + (sx[a] - sx[c]) * py) / d;
							float w2 = 1 - w0 - w1;
							if (w0 < -1e-4f || w1 < -1e-4f || w2 < -1e-4f) continue;
							float z = w0 * sz[a] + w1 * sz[b] + w2 * sz[c];
							int at = y * size + x;
							if (z <= depth[at]) continue;
							int colour = 0xFF46342C;
							if (!m.eyes) {
								float u = w0 * m.u[a] + w1 * m.u[b] + w2 * m.u[c];
								float v = w0 * m.v[a] + w1 * m.v[b] + w2 * m.v[c];
								int tx = Math.floorMod((int) (u * part.texW), part.texW);
								int ty = Math.floorMod((int) (v * part.texH), part.texH);
								colour = part.tex[ty * part.texW + tx];
							}
							if ((colour >>> 24) <= 100) continue;
							img[at] = colour | 0xFF000000;
							depth[at] = z;
						}
					}
				}
			}
		}
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		out.setRGB(0, 0, size, size, img, 0, size);
		return out;
	}
}
