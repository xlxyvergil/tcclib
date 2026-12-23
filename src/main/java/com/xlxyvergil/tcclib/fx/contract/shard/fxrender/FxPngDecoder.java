package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Minimal deterministic PNG reader for the runtime's own generated RGBA8 sprites (8-bit, colour
 * type 6, non-interlaced). Implemented with java.util.zip only so the product backend does not
 * depend on java.desktop/ImageIO or on game image classes. Output pixels are packed little-endian
 * as {@code R | G<<8 | B<<16 | A<<24} (straight alpha).
 */
final class FxPngDecoder {

    private FxPngDecoder() {
    }

    static final class Image {
        final int width;
        final int height;
        final int[] rgba;

        Image(int width, int height, int[] rgba) {
            this.width = width;
            this.height = height;
            this.rgba = rgba;
        }
    }

    static Image decode(InputStream in) throws IOException {
        byte[] all = in.readAllBytes();
        if (all.length < 8 || (all[0] & 0xff) != 0x89 || all[1] != 'P' || all[2] != 'N' || all[3] != 'G') {
            throw new IOException("not a PNG signature");
        }
        int pos = 8;
        int width = -1, height = -1;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        boolean sawEnd = false;
        while (pos + 8 <= all.length) {
            int len = ((all[pos] & 0xff) << 24) | ((all[pos + 1] & 0xff) << 16) | ((all[pos + 2] & 0xff) << 8) | (all[pos + 3] & 0xff);
            String type = new String(all, pos + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
            int dataStart = pos + 8;
            if (len < 0 || dataStart + len + 4 > all.length) throw new IOException("truncated PNG chunk " + type);
            if (type.equals("IHDR")) {
                if (len != 13) throw new IOException("bad IHDR length");
                width = be32(all, dataStart);
                height = be32(all, dataStart + 4);
                int bitDepth = all[dataStart + 8] & 0xff;
                int colorType = all[dataStart + 9] & 0xff;
                int compression = all[dataStart + 10] & 0xff;
                int filter = all[dataStart + 11] & 0xff;
                int interlace = all[dataStart + 12] & 0xff;
                if (bitDepth != 8 || colorType != 6 || compression != 0 || filter != 0 || interlace != 0) {
                    throw new IOException("unsupported PNG layout (need RGBA8 non-interlaced)");
                }
            } else if (type.equals("IDAT")) {
                idat.write(all, dataStart, len);
            } else if (type.equals("IEND")) {
                sawEnd = true;
            }
            pos = dataStart + len + 4;
        }
        if (width <= 0 || height <= 0 || width > 8192 || height > 8192 || width * height > 8_388_608) {
            throw new IOException("invalid or unsupported PNG dimensions " + width + "x" + height);
        }
        if (!sawEnd) throw new IOException("PNG missing IEND");
        int stride = width * 4;
        byte[] raw = new byte[(stride + 1) * height];
        Inflater inf = new Inflater();
        try {
            inf.setInput(idat.toByteArray());
            int off = 0;
            while (off < raw.length) {
                int n = inf.inflate(raw, off, raw.length - off);
                if (n == 0) {
                    if (inf.finished()) break;
                    throw new IOException("truncated PNG image data");
                }
                off += n;
            }
            if (off != raw.length) throw new IOException("PNG image data length mismatch");
        } catch (DataFormatException e) {
            throw new IOException("corrupt PNG zlib stream: " + e.getMessage());
        } finally {
            inf.end();
        }
        // undo per-scanline filters (0 none, 1 sub, 2 up, 3 average, 4 paeth)
        byte[] out = new byte[stride * height];
        for (int y = 0; y < height; y++) {
            int filter = raw[y * (stride + 1)] & 0xff;
            int src = y * (stride + 1) + 1;
            int dst = y * stride;
            for (int x = 0; x < stride; x++) {
                int cur = raw[src + x] & 0xff;
                int a = x >= 4 ? out[dst + x - 4] & 0xff : 0;
                int b = y > 0 ? out[dst - stride + x] & 0xff : 0;
                int c = (x >= 4 && y > 0) ? out[dst - stride + x - 4] & 0xff : 0;
                int val;
                switch (filter) {
                    case 0 -> val = cur;
                    case 1 -> val = cur + a;
                    case 2 -> val = cur + b;
                    case 3 -> val = cur + ((a + b) >>> 1);
                    case 4 -> val = cur + paeth(a, b, c);
                    default -> throw new IOException("unknown PNG filter " + filter);
                }
                out[dst + x] = (byte) val;
            }
        }
        int[] rgba = new int[width * height];
        for (int i = 0; i < rgba.length; i++) {
            int r = out[i * 4] & 0xff, g = out[i * 4 + 1] & 0xff, b = out[i * 4 + 2] & 0xff, a = out[i * 4 + 3] & 0xff;
            rgba[i] = r | (g << 8) | (b << 16) | (a << 24);
        }
        return new Image(width, height, rgba);
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }

    private static int be32(byte[] d, int o) {
        return ((d[o] & 0xff) << 24) | ((d[o + 1] & 0xff) << 16) | ((d[o + 2] & 0xff) << 8) | (d[o + 3] & 0xff);
    }
}
