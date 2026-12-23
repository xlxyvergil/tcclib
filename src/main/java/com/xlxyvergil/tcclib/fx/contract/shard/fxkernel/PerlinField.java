package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

/**
 * Independent implementation of the classic improved Perlin gradient noise (K. Perlin, 2002)
 * using the published 256-entry reference permutation/gradient set, with the multi-octave
 * sampling convention measured from the real jars by the C1 kernel oracle:
 *
 * <ul>
 *   <li>{@code smoothNoise(seed,x,y,z)} offsets the x coordinate twice and y once by the seed
 *       (the 1.x generator behaved this way and the modern "legacy" path preserved it bit for bit);
 *       z receives no seed offset.</li>
 *   <li>{@code noise(dims,seed,input)} sums {@code smoothNoise(seed, input/s, ...) * s} for
 *       s = 35, 17.5, ..., down to 1 and divides by 35. dims=1 passes (s,0,0); dims=2 (s,s,0);
 *       dims=3 (s,s,s).</li>
 * </ul>
 *
 * This class is pure Java and holds no third-party code; its behaviour is checked against the
 * real-jar raw Perlin samples and complete NoiseSetting runtime samples in FxKernelOracleTest.
 */
final class PerlinField {

    private static final int[] PERMUTATION = {
            151, 160, 137, 91, 90, 15, 131, 13, 201, 95, 96, 53, 194, 233, 7, 225, 140, 36, 103, 30, 69, 142, 8, 99,
            37, 240, 21, 10, 23, 190, 6, 148, 247, 120, 234, 75, 0, 26, 197, 62, 94, 252, 219, 203, 117, 35, 11, 32,
            57, 177, 33, 88, 237, 149, 56, 87, 174, 20, 125, 136, 171, 168, 68, 175, 74, 165, 71, 134, 139, 48, 27,
            166, 77, 146, 158, 231, 83, 111, 229, 122, 60, 211, 133, 230, 220, 105, 92, 41, 55, 46, 245, 40, 244, 102,
            143, 54, 65, 25, 63, 161, 1, 216, 80, 73, 209, 76, 132, 187, 208, 89, 18, 169, 200, 196, 135, 130, 116,
            188, 159, 86, 164, 100, 109, 198, 173, 186, 3, 64, 52, 217, 226, 250, 124, 123, 5, 202, 38, 147, 118, 126,
            255, 82, 85, 212, 207, 206, 59, 227, 47, 16, 58, 17, 182, 189, 28, 42, 223, 183, 170, 213, 119, 248, 152,
            2, 44, 154, 163, 70, 221, 153, 101, 155, 167, 43, 172, 9, 129, 22, 39, 253, 19, 98, 108, 110, 79, 113, 224,
            232, 178, 185, 112, 104, 218, 246, 97, 228, 251, 34, 242, 193, 238, 210, 144, 12, 191, 179, 162, 241, 81,
            51, 145, 235, 249, 14, 239, 107, 49, 192, 214, 31, 181, 199, 106, 157, 184, 84, 204, 176, 115, 121, 50,
            45, 127, 4, 150, 254, 138, 236, 205, 93, 222, 114, 67, 29, 24, 72, 243, 141, 128, 195, 78, 66, 215, 61,
            156, 180
    };

    private static final int[] P = new int[512];
    private static final double OCTAVE_BASE = 35.0d;

    static {
        for (int i = 0; i < 256; i++) {
            P[i] = PERMUTATION[i];
            P[256 + i] = PERMUTATION[i];
        }
    }

    private PerlinField() {
    }

    /** Classic quintic fade. */
    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0d - 15.0d) + 10.0d);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    /** Gradients indexed by the low nibble of the hash: four diagonals plus the six axis directions. */
    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** One octave of improved noise at lattice-space coordinates, with the measured legacy seed offset. */
    static double smoothNoise(double seed, double xIn, double yIn, double zIn) {
        double x = xIn + seed + seed;
        double y = yIn + seed;
        double z = zIn;
        double fx = Math.floor(x);
        double fy = Math.floor(y);
        double fz = Math.floor(z);
        int xi = ((int) fx) & 255;
        int yi = ((int) fy) & 255;
        int zi = ((int) fz) & 255;
        double dx = x - fx;
        double dy = y - fy;
        double dz = z - fz;
        double u = fade(dx);
        double v = fade(dy);
        double w = fade(dz);
        int a = P[xi] + yi;
        int aa = P[a] + zi;
        int ab = P[a + 1] + zi;
        int b = P[xi + 1] + yi;
        int ba = P[b] + zi;
        int bb = P[b + 1] + zi;
        double nearPlane = lerp(v,
                lerp(u, grad(P[aa], dx, dy, dz), grad(P[ba], dx - 1.0d, dy, dz)),
                lerp(u, grad(P[ab], dx, dy - 1.0d, dz), grad(P[bb], dx - 1.0d, dy - 1.0d, dz)));
        if (w == 0.0d && nearPlane != 0.0d) return nearPlane;
        double farPlane = lerp(v,
                lerp(u, grad(P[aa + 1], dx, dy, dz - 1.0d), grad(P[ba + 1], dx - 1.0d, dy, dz - 1.0d)),
                lerp(u, grad(P[ab + 1], dx, dy - 1.0d, dz - 1.0d), grad(P[bb + 1], dx - 1.0d, dy - 1.0d, dz - 1.0d)));
        return lerp(w, nearPlane, farPlane);
    }

    /**
     * Multi-octave sample. {@code dimensions} is 1, 2 or 3: the same value is supplied to that many
     * axes (the 1.x/legacy NoiseSetting convention); remaining axes are zero.
     */
    static double noise(int dimensions, double seed, double input) {
        double y = dimensions >= 2 ? input : 0.0d;
        double z = dimensions == 3 ? input : 0.0d;
        return octaves(seed, input, y, z);
    }

    /** General multi-octave sum with independent lattice-space coordinates (used for raw 2D/3D samples). */
    static double octaves(double seed, double x, double y, double z) {
        double sum = 0.0d;
        double size = OCTAVE_BASE;
        while (size >= 1.0d) {
            sum += smoothNoise(seed, x / size, y / size, z / size) * size;
            size /= 2.0d;
        }
        return sum / OCTAVE_BASE;
    }
}
