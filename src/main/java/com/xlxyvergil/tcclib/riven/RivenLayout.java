package com.xlxyvergil.tcclib.riven;

import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;
import java.util.List;

/** 词条布局：词条数量与是否有负面。 */
public final class RivenLayout {

    public static final RivenLayout C2N0 = new RivenLayout(2, false, -1);
    public static final RivenLayout C3N0 = new RivenLayout(3, false, -1);
    public static final RivenLayout C4N0 = new RivenLayout(4, false, -1);
    public static final RivenLayout C2N1 = new RivenLayout(2, true, 1);
    public static final RivenLayout C3N1 = new RivenLayout(3, true, 2);
    public static final RivenLayout C4N1 = new RivenLayout(4, true, 3);

    private static final RivenLayout[] VALUES = {C2N0, C3N0, C4N0, C2N1, C3N1, C4N1};
    private static final int MIN_COUNT = 2;
    private static final int MAX_COUNT = 4;
    /** 条数权重 45/35/20，除以 100 即概率 P。 */
    private static final int[] COUNT_WEIGHTS = {45, 35, 20};

    private final int count;
    private final boolean hasNegative;
    private final int negativeIndex;

    private RivenLayout(int count, boolean hasNegative, int negativeIndex) {
        this.count = count;
        this.hasNegative = hasNegative;
        this.negativeIndex = hasNegative ? negativeIndex : -1;
    }

    /** 按 45/35/20 抽条数。 */
    public static int rollCount(RandomSource random) {
        return rollCount(MIN_COUNT, random);
    }

    /** 在 [minCount, 4] 内按权重抽条数。 */
    public static int rollCount(int minCount, RandomSource random) {
        int low = Math.max(MIN_COUNT, Math.min(minCount, MAX_COUNT));
        int total = 0;
        for (int count = low; count <= MAX_COUNT; count++) {
            total += COUNT_WEIGHTS[count - MIN_COUNT];
        }
        int roll = random.nextInt(total);
        for (int count = low; count <= MAX_COUNT; count++) {
            roll -= COUNT_WEIGHTS[count - MIN_COUNT];
            if (roll < 0) {
                return count;
            }
        }
        return MAX_COUNT;
    }

    /**
     * 该条数的概率 P：0.45 / 0.35 / 0.20。
     *
     * @param count 越界钳到 [2,4]
     */
    public static double chanceOf(int count) {
        return COUNT_WEIGHTS[clampCount(count) - MIN_COUNT] / 100.0D;
    }

    /** 按条数与是否有负面取布局。 */
    public static RivenLayout of(int count, boolean hasNegative) {
        int safeCount = clampCount(count);
        return hasNegative
                ? new RivenLayout(safeCount, true, safeCount - 1)
                : new RivenLayout(safeCount, false, -1);
    }

    /** 按条数与负面下标取布局，下标为负表示无负面。 */
    public static RivenLayout of(int count, int negativeIndex) {
        int safeCount = clampCount(count);
        if (negativeIndex < 0) {
            return of(safeCount, false);
        }
        return new RivenLayout(safeCount, true, Math.min(negativeIndex, safeCount - 1));
    }

    /** 换负面下标，越界钳到最后一槽。 */
    public RivenLayout withNegativeIndex(int index) {
        if (!this.hasNegative) {
            return this;
        }
        if (index < 0) {
            return of(this.count, true);
        }
        int safeIndex = Math.min(index, this.count - 1);
        return safeIndex == this.negativeIndex ? this : new RivenLayout(this.count, true, safeIndex);
    }

    public String id() {
        return this.count + (this.hasNegative ? "_1" : "_0");
    }

    public int count() {
        return this.count;
    }

    public int size() {
        return this.count;
    }

    public boolean hasNegative() {
        return this.hasNegative;
    }

    /** 负面词条下标，无负面时 -1。 */
    public int negativeIndex() {
        return this.negativeIndex;
    }

    public boolean isNegativeSlot(int index) {
        return this.hasNegative && index == this.negativeIndex;
    }

    @Nullable
    public static RivenLayout byId(String id) {
        if (id == null) {
            return null;
        }
        int underscore = id.indexOf('_');
        if (underscore <= 0 || underscore == id.length() - 1) {
            return null;
        }
        try {
            int count = Integer.parseInt(id.substring(0, underscore));
            int flag = Integer.parseInt(id.substring(underscore + 1));
            if (count < MIN_COUNT || count > MAX_COUNT) {
                return null;
            }
            return of(count, flag == 1);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static List<RivenLayout> all() {
        return List.of(VALUES);
    }

    private static int clampCount(int count) {
        return Math.max(MIN_COUNT, Math.min(count, MAX_COUNT));
    }
}
