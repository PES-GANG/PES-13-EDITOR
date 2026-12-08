package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A PES 2013 face or hair .bin: read and draw (knowledge doc 28).
 * WESYS container with 3+ items: KTMDL near model, KTMDL far model, WE00 holding a DDS texture
 * (and on many game faces a 4th relief texture, ignored here). Meshes are triangle strips;
 * position is float3 at 0, normal is usage 0x12 (type 2), first UV is usage 0x16.
 */
public class FaceModel {
	public static final int FACE_BONES = 29;
	public static final int HAIR_BONES = 3;

	static class Mesh {
		float[] x, y, z, u, v;
		float[] nx, ny, nz;
		int[] tri; // 3 vertex indices per triangle
		boolean eyes; // negative U: the game's shared eye texture, drawn procedurally here
	}

	private static class TransTri {
		final float meanZ;
		final int a, b, c;
		final float[] sx, sy, sz, nx, ny, nz;
		final Mesh mesh;
		final FaceModel part;

		TransTri(float meanZ, int a, int b, int c, float[] sx, float[] sy, float[] sz,
				float[] nx, float[] ny, float[] nz, Mesh mesh, FaceModel part) {
			this.meanZ = meanZ;
			this.a = a;
			this.b = b;
			this.c = c;
			this.sx = sx;
			this.sy = sy;
			this.sz = sz;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.mesh = mesh;
			this.part = part;
		}
	}

	private static final class PosKey {
		final int x, y, z;

		PosKey(float fx, float fy, float fz) {
			this.x = Math.round(fx * 100000f);
			this.y = Math.round(fy * 100000f);
			this.z = Math.round(fz * 100000f);
		}

		public int hashCode() {
			return (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
		}

		public boolean equals(Object o) {
			if (!(o instanceof PosKey)) return false;
			PosKey p = (PosKey) o;
			return x == p.x && y == p.y && z == p.z;
		}
	}

	final List<Mesh> meshes = new ArrayList<Mesh>();
	int[] tex;
	int texW, texH;
	int bones;
	boolean hasSoftAlpha;

	public static FaceModel load(File f) throws IOException {
		return parse(Files.readAllBytes(f.toPath()));
	}

	public static FaceModel parse(byte[] bin) throws IOException {
		try {
			TexContainer c = TexContainer.parse(Afs.unpack(bin));
			if (c == null || c.count() < 3) throw new IOException("Not a PES 2013 face/hair file.");
			byte[] texItem = c.item(2);
			if (texItem.length < 20 || !"WE00".equals(new String(texItem, 0, 4, "US-ASCII"))
					|| !"DDS ".equals(new String(texItem, 16, 4, "US-ASCII"))) {
				throw new IOException("Not a PES 2013 face/hair file (no WE00/DDS texture).");
			}
			FaceModel m = new FaceModel();
			m.readModel(c.item(0));
			m.readTexture(texItem);
			return m;
		} catch (IOException e) {
			throw e;
		} catch (RuntimeException e) {
			throw new IOException("Damaged or foreign face/hair file.", e);
		}
	}

	private static float f32(byte[] b, int a) {
		return Float.intBitsToFloat(Afs.le32(b, a));
	}

	private static float[][] computeNormals(float[] x, float[] y, float[] z, int[] tri) {
		int n = x.length;
		Map<PosKey, Integer> map = new HashMap<PosKey, Integer>(n * 2);
		int[] weld = new int[n];
		int unique = 0;
		for (int i = 0; i < n; i++) {
			PosKey key = new PosKey(x[i], y[i], z[i]);
			Integer idx = map.get(key);
			if (idx == null) {
				idx = unique++;
				map.put(key, idx);
			}
			weld[i] = idx;
		}
		float[] ax = new float[unique], ay = new float[unique], az = new float[unique];
		for (int k = 0; k < tri.length; k += 3) {
			int i0 = tri[k], i1 = tri[k + 1], i2 = tri[k + 2];
			float e1x = x[i1] - x[i0], e1y = y[i1] - y[i0], e1z = z[i1] - z[i0];
			float e2x = x[i2] - x[i0], e2y = y[i2] - y[i0], e2z = z[i2] - z[i0];
			float cx = e1y * e2z - e1z * e2y;
			float cy = e1z * e2x - e1x * e2z;
			float cz = e1x * e2y - e1y * e2x;
			int w0 = weld[i0], w1 = weld[i1], w2 = weld[i2];
			ax[w0] += cx; ay[w0] += cy; az[w0] += cz;
			ax[w1] += cx; ay[w1] += cy; az[w1] += cz;
			ax[w2] += cx; ay[w2] += cy; az[w2] += cz;
		}
		for (int i = 0; i < unique; i++) {
			float len = (float) Math.sqrt(ax[i] * ax[i] + ay[i] * ay[i] + az[i] * az[i]);
			if (len > 1e-8f) {
				ax[i] /= len;
				ay[i] /= len;
				az[i] /= len;
			} else {
				az[i] = 1f;
			}
		}
		float[] nx = new float[n], ny = new float[n], nz = new float[n];
		for (int i = 0; i < n; i++) {
			int w = weld[i];
			nx[i] = ax[w];
			ny[i] = ay[w];
			nz[i] = az[w];
		}
		return new float[][] { nx, ny, nz };
	}

	private void readModel(byte[] b) throws IOException {
		if (b.length < 0x38 || !"KTMDL".equals(new String(b, 0, 5, "US-ASCII"))) throw new IOException("Not a KTMDL model.");
		bones = Afs.le32(b, 0x18);
		boolean isFace = (bones == FACE_BONES);
		int n = Afs.le32(b, 0x30), table = Afs.le32(b, 0x34);
		for (int k = 0; k < n / 2; k++) {
			int vr = table + 64 * k, ir = vr + 32;
			int off = vr + Afs.le32(b, vr), count = Afs.le32(b, vr + 4);
			int stride = b[vr + 9] & 255, elements = b[vr + 10] & 255, decl = vr + Afs.le32(b, vr + 12);
			int uvAt = -1, nrmAt = -1;
			for (int e = 0; e < elements; e++) {
				int type = b[decl + 4 * e + 2] & 255;
				int usage = b[decl + 4 * e + 3] & 255;
				int pos = b[decl + 4 * e + 1] & 255;
				if (uvAt < 0 && usage == 0x16) uvAt = pos;
				if (nrmAt < 0 && usage == 0x12 && type == 2) nrmAt = pos;
			}
			int io = ir + Afs.le32(b, ir), ic = Afs.le32(b, ir + 4);
			if (count <= 0 || ic < 3) continue;
			int[] tri = new int[Math.max(0, ic - 2) * 3];
			int t = 0;
			for (int i = 0; i + 2 < ic; i++) {
				int p = Afs.le16(b, io + 2 * i), q = Afs.le16(b, io + 2 * i + 2), r = Afs.le16(b, io + 2 * i + 4);
				if (p == q || q == r || p == r || p >= count || q >= count || r >= count) continue;
				tri[t++] = p;
				tri[t++] = q;
				tri[t++] = r;
			}
			if (t == 0) continue;

			Mesh m = new Mesh();
			m.x = new float[count];
			m.y = new float[count];
			m.z = new float[count];
			m.u = new float[count];
			m.v = new float[count];
			m.tri = Arrays.copyOf(tri, t);
			float minU = 1e9f, maxU = -1e9f, maxV = -1e9f;
			for (int i = 0; i < count; i++) {
				int a = off + i * stride;
				m.x[i] = f32(b, a);
				m.y[i] = f32(b, a + 4);
				m.z[i] = f32(b, a + 8);
				if (uvAt >= 0 && uvAt + 8 <= stride) {
					m.u[i] = f32(b, a + uvAt);
					m.v[i] = f32(b, a + uvAt + 4);
				}
				if (m.u[i] < minU) minU = m.u[i];
				if (m.u[i] > maxU) maxU = m.u[i];
				if (m.v[i] > maxV) maxV = m.v[i];
			}
			// Doc 28: small layer in front of the eyes has its own material; drawn with skin it hides the eyes
			if (isFace && count < 100 && minU > 0.55f && maxV < 0.2f) continue;

			m.eyes = maxU < 0;
			if (nrmAt >= 0 && nrmAt + 12 <= stride) {
				m.nx = new float[count];
				m.ny = new float[count];
				m.nz = new float[count];
				float[][] fallback = null;
				for (int i = 0; i < count; i++) {
					int a = off + i * stride + nrmAt;
					float nx = f32(b, a), ny = f32(b, a + 4), nz = f32(b, a + 8);
					float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
					if (len > 1e-6f) {
						m.nx[i] = nx / len;
						m.ny[i] = ny / len;
						m.nz[i] = nz / len;
					} else {
						if (fallback == null) fallback = computeNormals(m.x, m.y, m.z, m.tri);
						m.nx[i] = fallback[0][i];
						m.ny[i] = fallback[1][i];
						m.nz[i] = fallback[2][i];
					}
				}
			} else {
				float[][] nrm = computeNormals(m.x, m.y, m.z, m.tri);
				m.nx = nrm[0];
				m.ny = nrm[1];
				m.nz = nrm[2];
			}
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
		hasSoftAlpha = false;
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
					if (x < texW && y < texH) {
						int argb = (!four4 && code == 3) ? 0 : (alpha[i] << 24) | col[code];
						tex[y * texW + x] = argb;
						if ((argb >>> 24) < 245) hasSoftAlpha = true;
					}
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

	// ---- 3-point studio lighting (camera space, +z toward camera) ----
	private static final float LK_X, LK_Y, LK_Z;
	private static final float LF_X, LF_Y, LF_Z;
	private static final float HK_X, HK_Y, HK_Z;

	static {
		float lk = (float) Math.sqrt(0.34f * 0.34f + 0.44f * 0.44f + 0.83f * 0.83f);
		LK_X = -0.34f / lk; LK_Y = 0.44f / lk; LK_Z = 0.83f / lk;
		float lf = (float) Math.sqrt(0.55f * 0.55f + 0.14f * 0.14f + 0.82f * 0.82f);
		LF_X = 0.55f / lf; LF_Y = 0.14f / lf; LF_Z = 0.82f / lf;
		float hx = LK_X, hy = LK_Y, hz = LK_Z + 1f;
		float hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
		HK_X = hx / hl; HK_Y = hy / hl; HK_Z = hz / hl;
	}

	private static float clamp(float v, float lo, float hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}

	private static int clamp255(float v) {
		int i = (int) (v + 0.5f);
		return i < 0 ? 0 : (i > 255 ? 255 : i);
	}

	private static void sampleBilinear(FaceModel part, float u, float v, float[] out) {
		int tw = part.texW, th = part.texH;
		float fx = (u * tw - 0.5f) % tw;
		if (fx < 0) fx += tw;
		float fy = (v * th - 0.5f) % th;
		if (fy < 0) fy += th;
		int x0 = (int) fx;
		int y0 = (int) fy;
		if (x0 >= tw) x0 = 0;
		if (y0 >= th) y0 = 0;
		int x1 = x0 + 1 < tw ? x0 + 1 : 0;
		int y1 = y0 + 1 < th ? y0 + 1 : 0;
		float dx = fx - x0, dy = fy - y0;
		float w00 = (1f - dx) * (1f - dy);
		float w10 = dx * (1f - dy);
		float w01 = (1f - dx) * dy;
		float w11 = dx * dy;
		int[] t = part.tex;
		int r0 = y0 * tw, r1 = y1 * tw;
		int c00 = t[r0 + x0], c10 = t[r0 + x1], c01 = t[r1 + x0], c11 = t[r1 + x1];
		out[0] = ((c00 >> 16) & 255) * w00 + ((c10 >> 16) & 255) * w10 + ((c01 >> 16) & 255) * w01 + ((c11 >> 16) & 255) * w11;
		out[1] = ((c00 >> 8) & 255) * w00 + ((c10 >> 8) & 255) * w10 + ((c01 >> 8) & 255) * w01 + ((c11 >> 8) & 255) * w11;
		out[2] = (c00 & 255) * w00 + (c10 & 255) * w10 + (c01 & 255) * w01 + (c11 & 255) * w11;
		out[3] = ((c00 >>> 24) & 255) * w00 + ((c10 >>> 24) & 255) * w10 + ((c01 >>> 24) & 255) * w01 + ((c11 >>> 24) & 255) * w11;
	}

	/** Natural shaded procedural eye texture centered at (-0.5, 0.5). */
	private static void sampleEye(float u, float v, float[] out) {
		float du = u + 0.5f, dv = v - 0.5f;
		float r = (float) Math.sqrt(du * du + dv * dv);
		float rNorm = r / 0.45f;
		float scleraShade = clamp(1f - 0.18f * rNorm * rNorm - clamp(-dv * 0.55f, 0f, 0.25f), 0.70f, 1f);
		float cr = 224f * scleraShade, cg = 212f * scleraShade, cb = 205f * scleraShade;
		if (r < 0.062f) {
			cr = 14f; cg = 11f; cb = 10f;
		} else if (r < 0.142f) {
			float t = clamp((r - 0.06f) / 0.082f, 0f, 1f);
			cr = 112f - 38f * t;
			cg = 74f - 28f * t;
			cb = 46f - 18f * t;
		} else if (r < 0.162f) {
			cr = 38f; cg = 26f; cb = 20f;
		}
		float d1 = (du + 0.045f) * (du + 0.045f) + (dv + 0.048f) * (dv + 0.048f);
		float d2 = (du - 0.055f) * (du - 0.055f) + (dv - 0.052f) * (dv - 0.052f);
		float hi = clamp((float) Math.exp(-d1 / (2f * 0.022f * 0.022f))
				+ 0.45f * (float) Math.exp(-d2 / (2f * 0.014f * 0.014f)), 0f, 1f);
		float inv = 1f - hi;
		out[0] = cr * inv + 250f * hi;
		out[1] = cg * inv + 250f * hi;
		out[2] = cb * inv + 250f * hi;
		out[3] = 255f;
	}

	private static int shadeRgb(float r, float g, float b, float nx, float ny, float nz, boolean isEye) {
		float ndK = clamp((nx * LK_X + ny * LK_Y + nz * LK_Z + 0.25f) / 1.25f, 0f, 1f);
		float ndF = clamp((nx * LF_X + ny * LF_Y + nz * LF_Z + 0.15f) / 1.15f, 0f, 1f);
		float ndH = clamp(nx * HK_X + ny * HK_Y + nz * HK_Z, 0f, 1f);
		float lr, lg, lb;
		if (isEye) {
			float spec = (float) Math.pow(ndH, 64.0) * 55f;
			float diff = 0.42f + 0.56f * ndK + 0.14f * ndF;
			lr = r * diff + spec;
			lg = g * diff + spec;
			lb = b * diff + spec;
		} else {
			float ndV = clamp(nz, 0f, 1f);
			float rim = (float) Math.pow(1f - ndV, 2.6) * 0.16f;
			float spec = (float) Math.pow(ndH, 18.0) * 18f;
			float k = 0.34f + 0.60f * ndK;
			float f = 0.16f * ndF;
			float add = spec + rim * 120f;
			lr = r * (k * 1.02f + f * 0.92f) + add;
			lg = g * (k * 1.00f + f * 0.96f) + add;
			lb = b * (k * 0.98f + f * 1.04f) + add;
		}
		return 0xFF000000 | (clamp255(lr) << 16) | (clamp255(lg) << 8) | clamp255(lb);
	}

	private static int[] studioBackground(int size) {
		int[] img = new int[size * size];
		float invR = 1f / (size * 0.62f);
		float cx = size * 0.5f, cy = size * 0.42f;
		for (int y = 0; y < size; y++) {
			float dy = (y - cy) * invR;
			float dy2 = dy * dy;
			int row = y * size;
			for (int x = 0; x < size; x++) {
				float dx = (x - cx) * invR;
				float vig = clamp(1.18f - 0.42f * (dx * dx + dy2), 0.62f, 1.18f);
				int r = clamp255(52f * vig), g = clamp255(58f * vig), b = clamp255(68f * vig);
				img[row + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
			}
		}
		return img;
	}

	/** Draws the parts (face, hair; nulls are skipped) turned by yaw degrees. */
	public static BufferedImage render(int size, double yaw, FaceModel... parts) {
		return render(size, yaw, 0.0, 1.0, 1, parts);
	}

	/** Draws the parts with perspective projection, studio lighting, bilinear textures and alpha-blended hair. */
	public static BufferedImage render(int size, double yaw, double pitch, double zoom, int supersample, FaceModel... parts) {
		int ss = supersample > 1 ? 2 : 1;
		int[] raw = renderPixels(size * ss, yaw, pitch, zoom, parts);
		int[] outPixels;
		if (ss == 1) {
			outPixels = raw;
		} else {
			int w2 = size * 2;
			outPixels = new int[size * size];
			for (int y = 0; y < size; y++) {
				int r0 = (y * 2) * w2, r1 = r0 + w2, dst = y * size;
				for (int x = 0; x < size; x++) {
					int x2 = x * 2;
					int c0 = raw[r0 + x2], c1 = raw[r0 + x2 + 1], c2 = raw[r1 + x2], c3 = raw[r1 + x2 + 1];
					int cr = (((c0 >> 16) & 255) + ((c1 >> 16) & 255) + ((c2 >> 16) & 255) + ((c3 >> 16) & 255) + 2) >> 2;
					int cg = (((c0 >> 8) & 255) + ((c1 >> 8) & 255) + ((c2 >> 8) & 255) + ((c3 >> 8) & 255) + 2) >> 2;
					int cb = ((c0 & 255) + (c1 & 255) + (c2 & 255) + (c3 & 255) + 2) >> 2;
					outPixels[dst + x] = 0xFF000000 | (cr << 16) | (cg << 8) | cb;
				}
			}
		}
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		out.setRGB(0, 0, size, size, outPixels, 0, size);
		return out;
	}

	private static int[] renderPixels(int size, double yaw, double pitch, double zoom, FaceModel... parts) {
		int[] img = studioBackground(size);
		float[] depth = new float[size * size];
		Arrays.fill(depth, -1e9f);

		double ay = Math.toRadians(yaw), ap = Math.toRadians(pitch);
		float cy = (float) Math.cos(ay), sy = (float) Math.sin(ay);
		float cp = (float) Math.cos(ap), sp = (float) Math.sin(ap);
		// rot = rot_x(pitch) * rot_y(yaw)
		float r00 = cy, r02 = sy;
		float r10 = sp * sy, r11 = cp, r12 = -sp * cy;
		float r20 = -cp * sy, r21 = sp, r22 = cp * cy;

		float camZ = 0.72f;
		float scale = (size / 0.29f) * (float) zoom;
		float half = size * 0.5f;
		float[] rgba = new float[4];
		List<TransTri> translucent = new ArrayList<TransTri>();

		// Pass 1: opaque geometry (and opaque core of hair)
		for (FaceModel part : parts) {
			if (part == null) continue;
			boolean softAlpha = part.hasSoftAlpha;
			float alphaThresh = softAlpha ? 215f : 100f;
			for (Mesh m : part.meshes) {
				int n = m.x.length;
				float[] sx = new float[n], syArr = new float[n], sz = new float[n];
				float[] rnx = new float[n], rny = new float[n], rnz = new float[n];
				for (int i = 0; i < n; i++) {
					float vx = m.x[i], vy = m.y[i], vz = m.z[i];
					float px = r00 * vx + r02 * vz;
					float py = r10 * vx + r11 * vy + r12 * vz;
					float pz = r20 * vx + r21 * vy + r22 * vz;
					float persp = camZ / Math.max(camZ - pz, 0.15f);
					sx[i] = half + px * scale * persp;
					syArr[i] = half - (py - 0.036f) * scale * persp;
					sz[i] = pz;

					float nx = m.nx[i], ny = m.ny[i], nz = m.nz[i];
					rnx[i] = r00 * nx + r02 * nz;
					rny[i] = r10 * nx + r11 * ny + r12 * nz;
					rnz[i] = r20 * nx + r21 * ny + r22 * nz;
				}
				for (int k = 0; k < m.tri.length; k += 3) {
					int a = m.tri[k], b = m.tri[k + 1], c = m.tri[k + 2];
					float ax = sx[a], ay0 = syArr[a], bx = sx[b], by = syArr[b], cx = sx[c], cy0 = syArr[c];
					float d = (by - cy0) * (ax - cx) + (cx - bx) * (ay0 - cy0);
					if (Math.abs(d) < 1e-6f) continue;
					int x0 = Math.max(0, (int) Math.min(ax, Math.min(bx, cx)));
					int x1 = Math.min(size, (int) Math.max(ax, Math.max(bx, cx)) + 2);
					int y0 = Math.max(0, (int) Math.min(ay0, Math.min(by, cy0)));
					int y1 = Math.min(size, (int) Math.max(ay0, Math.max(by, cy0)) + 2);
					if (x1 <= x0 || y1 <= y0) continue;
					if (softAlpha) {
						translucent.add(new TransTri((sz[a] + sz[b] + sz[c]) / 3f, a, b, c, sx, syArr, sz, rnx, rny, rnz, m, part));
					}
					float invD = 1f / d;
					float by_cy = by - cy0, cx_bx = cx - bx, cy_ay = cy0 - ay0, ax_cx = ax - cx;
					for (int y = y0; y < y1; y++) {
						float py = y + 0.5f - cy0;
						int row = y * size;
						for (int x = x0; x < x1; x++) {
							float px = x + 0.5f - cx;
							float w0 = (by_cy * px + cx_bx * py) * invD;
							float w1 = (cy_ay * px + ax_cx * py) * invD;
							float w2 = 1f - w0 - w1;
							if (w0 < -1e-4f || w1 < -1e-4f || w2 < -1e-4f) continue;
							float z = w0 * sz[a] + w1 * sz[b] + w2 * sz[c];
							int at = row + x;
							if (z <= depth[at]) continue;
							float u = w0 * m.u[a] + w1 * m.u[b] + w2 * m.u[c];
							float v = w0 * m.v[a] + w1 * m.v[b] + w2 * m.v[c];
							if (m.eyes) sampleEye(u, v, rgba);
							else sampleBilinear(part, u, v, rgba);
							if (rgba[3] <= alphaThresh) continue;
							float nx = w0 * rnx[a] + w1 * rnx[b] + w2 * rnx[c];
							float ny = w0 * rny[a] + w1 * rny[b] + w2 * rny[c];
							float nz = w0 * rnz[a] + w1 * rnz[b] + w2 * rnz[c];
							float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
							if (nl > 1e-8f) {
								nx /= nl; ny /= nl; nz /= nl;
							}
							if (softAlpha && nz < 0f) {
								nx = -nx; ny = -ny; nz = -nz;
							}
							img[at] = shadeRgb(rgba[0], rgba[1], rgba[2], nx, ny, nz, m.eyes);
							depth[at] = z;
						}
					}
				}
			}
		}

		// Pass 2: soft alpha-blended hair fringes (sorted back-to-front)
		if (!translucent.isEmpty()) {
			Collections.sort(translucent, new Comparator<TransTri>() {
				public int compare(TransTri t1, TransTri t2) {
					return Float.compare(t1.meanZ, t2.meanZ);
				}
			});
			for (TransTri tt : translucent) {
				int a = tt.a, b = tt.b, c = tt.c;
				float ax = tt.sx[a], ay0 = tt.sy[a], bx = tt.sx[b], by = tt.sy[b], cx = tt.sx[c], cy0 = tt.sy[c];
				float d = (by - cy0) * (ax - cx) + (cx - bx) * (ay0 - cy0);
				if (Math.abs(d) < 1e-6f) continue;
				int x0 = Math.max(0, (int) Math.min(ax, Math.min(bx, cx)));
				int x1 = Math.min(size, (int) Math.max(ax, Math.max(bx, cx)) + 2);
				int y0 = Math.max(0, (int) Math.min(ay0, Math.min(by, cy0)));
				int y1 = Math.min(size, (int) Math.max(ay0, Math.max(by, cy0)) + 2);
				if (x1 <= x0 || y1 <= y0) continue;
				float invD = 1f / d;
				float by_cy = by - cy0, cx_bx = cx - bx, cy_ay = cy0 - ay0, ax_cx = ax - cx;
				Mesh m = tt.mesh;
				for (int y = y0; y < y1; y++) {
					float py = y + 0.5f - cy0;
					int row = y * size;
					for (int x = x0; x < x1; x++) {
						float px = x + 0.5f - cx;
						float w0 = (by_cy * px + cx_bx * py) * invD;
						float w1 = (cy_ay * px + ax_cx * py) * invD;
						float w2 = 1f - w0 - w1;
						if (w0 < -1e-4f || w1 < -1e-4f || w2 < -1e-4f) continue;
						float z = w0 * tt.sz[a] + w1 * tt.sz[b] + w2 * tt.sz[c];
						int at = row + x;
						if (z <= depth[at] - 0.002f) continue;
						float u = w0 * m.u[a] + w1 * m.u[b] + w2 * m.u[c];
						float v = w0 * m.v[a] + w1 * m.v[b] + w2 * m.v[c];
						sampleBilinear(tt.part, u, v, rgba);
						if (rgba[3] <= 18f || rgba[3] > 215f) continue;
						float nx = w0 * tt.nx[a] + w1 * tt.nx[b] + w2 * tt.nx[c];
						float ny = w0 * tt.ny[a] + w1 * tt.ny[b] + w2 * tt.ny[c];
						float nz = w0 * tt.nz[a] + w1 * tt.nz[b] + w2 * tt.nz[c];
						float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
						if (nl > 1e-8f) {
							nx /= nl; ny /= nl; nz /= nl;
						}
						if (nz < 0f) {
							nx = -nx; ny = -ny; nz = -nz;
						}
						int lit = shadeRgb(rgba[0], rgba[1], rgba[2], nx, ny, nz, false);
						float af = rgba[3] / 255f, inv = 1f - af;
						int bg = img[at];
						int rr = clamp255(((bg >> 16) & 255) * inv + ((lit >> 16) & 255) * af);
						int gg = clamp255(((bg >> 8) & 255) * inv + ((lit >> 8) & 255) * af);
						int bb = clamp255((bg & 255) * inv + (lit & 255) * af);
						img[at] = 0xFF000000 | (rr << 16) | (gg << 8) | bb;
					}
				}
			}
		}
		return img;
	}
}
