package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

/**
 * Pure-CPU description of the offscreen Bloom target chain for one framebuffer size: one full
 * resolution emission mask plus {@code mips} progressively halved levels, each with its own blur
 * ping-pong texture. Used by the backend to allocate targets and by CPU tests to assert the
 * layout without pretending to test the GPU.
 */
public final class FxBloomLayout {

    public final int width;
    public final int height;
    public final int mips;
    public final int maskWidth;
    public final int maskHeight;
    private final int[] mipW;
    private final int[] mipH;

    public FxBloomLayout(int framebufferWidth, int framebufferHeight, int mips) {
        if (framebufferWidth < 1 || framebufferHeight < 1) {
            throw new IllegalArgumentException("framebuffer size must be >= 1: " + framebufferWidth + "x" + framebufferHeight);
        }
        if (mips < 1 || mips > 7) {
            throw new IllegalArgumentException("bloom mip count must be 1..7: " + mips);
        }
        this.width = framebufferWidth;
        this.height = framebufferHeight;
        this.mips = mips;
        this.maskWidth = framebufferWidth;
        this.maskHeight = framebufferHeight;
        this.mipW = new int[mips];
        this.mipH = new int[mips];
        for (int i = 0; i < mips; i++) {
            mipW[i] = Math.max(1, framebufferWidth >> (i + 1));
            mipH[i] = Math.max(1, framebufferHeight >> (i + 1));
        }
    }

    public int mipWidth(int level) {
        return mipW[level];
    }

    public int mipHeight(int level) {
        return mipH[level];
    }

    /** Total colour textures allocated: 1 mask + mips (bloom) + mips (blur scratch). */
    public int colorTextureCount() {
        return 1 + 2 * mips;
    }

    /** Number of FBOs: mask + one blur FBO per mip (each mip owns its final and scratch textures). */
    public int framebufferCount() {
        return 1 + mips;
    }

    /** Draw passes per frame for the blur/composite chain (excluding the mask/bright-pass source). */
    public int postPassCount() {
        // per mip: downsample (except mip0 sourced from mask) + blurH + blurV = 3 passes per mip
        // plus upsample accumulation for mip-1..0 plus final composite
        return mips * 3 + Math.max(0, mips - 1) + 1;
    }

    /** Estimated bytes of RGBA colour storage for all colour textures (4 or 8 bytes per pixel). */
    public long colorStorageBytes(boolean hdr) {
        long bpp = hdr ? 8L : 4L;
        long px = (long) maskWidth * maskHeight;
        for (int i = 0; i < mips; i++) px += 2L * mipW[i] * mipH[i];
        return px * bpp;
    }
}
