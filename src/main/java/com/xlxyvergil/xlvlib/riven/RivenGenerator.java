package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.fusion.EngineSettings;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 裂罅生成与刷新。D = clamp(a×b + e×E_WEIGHT - f×E_WEIGHT + c, 0.11, 1.0)，t = (D - 0.11) / 0.89。
 */
public final class RivenGenerator {

    /** D 的下界。 */
    private static final double LANDING_MIN = 0.11D;
    /** D 窗口的跨度。 */
    private static final double LANDING_SPAN = 0.89D;
    /** a 的步数，共 10 档。 */
    private static final int A_STEPS = 10;
    /** c 的步数，20 档。 */
    private static final int C_STEPS = 20;
    /** c 的起点。 */
    private static final double C_MIN = 0.445D;
    /** c 的跨度。 */
    private static final double C_SPAN = 0.2D;
    /** e / f 的权重。 */
    private static final double E_WEIGHT = 0.1D;
    /** 质量量化成 10 档，分母为 9。 */
    private static final int BUCKET_STEPS = 9;
    /** 有红条时的 b。 */
    private static final double B_ON = 0.2D;
    /** 无红条时的 b。 */
    private static final double B_OFF = 0.1D;
    /** 下窄带阈值的余量。 */
    private static final double LOW_SNAP_MARGIN = 0.02D;
    /** 上窄带阈值。 */
    private static final double EXTREME_HIGH = 0.91D;
    /** 跳极值的成功率阈值。 */
    private static final double EXTREME_SNAP = 0.5D;

    private static final int MIN_AFFIXES = 2;
    private static final int MAX_AFFIXES = 4;

    private RivenGenerator() {
    }

    /** 生成完整词条并写入 stack。 */
    public static ItemStack generate(RandomSource random) {
        RivenPoolManager.Candidate candidate = RivenPoolManager.rollCandidate(random);
        if (candidate == null) return ItemStack.EMPTY;
        RivenPool pool = candidate.pool();
        var type = candidate.type();
        ItemStack stack = new ItemStack(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get());
        WeaponModNbt.writeVariant(stack, type, RivenData.SERIES_ID);
        if (!generateInto(stack, pool, type, random)) return ItemStack.EMPTY;
        RivenPolarity.write(stack, RivenPolarity.initial(random));
        return stack;
    }

    /** Deterministic display-only stack. Its marker makes it ineligible for installation. */
    public static ItemStack sample(RivenPoolManager.Candidate candidate) {
        if (candidate == null || !candidate.pool().supports(candidate.type())) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get());
        WeaponModNbt.writeVariant(stack, candidate.type(), RivenData.SERIES_ID);
        com.xlxyvergil.xlvlib.util.ItemNbtHelper.updateTag(stack, tag -> tag.putBoolean("xlvlib_riven_display", true));
        return stack;
    }

    private static boolean generateInto(ItemStack stack, RivenPool pool, net.minecraft.resources.ResourceLocation type, RandomSource random) {
        List<RivenAffixDef> defs = pool.affixesFor(type);
        if (defs.size() < MIN_AFFIXES) {
            return false;
        }

        // 池子不够时退到能凑满的最大条数
        int count = Math.min(RivenLayout.rollCount(random), defs.size());
        // 质量基数每张掷一次
        double a = rollA(count, random);
        int negativeIndex = rollNegativeIndex(count, random);
        double b = negativeIndex >= 0 ? B_ON : B_OFF;
        double lowRed = redLowBand(count);

        Set<String> used = new HashSet<>();
        RivenAffix redAffix = null;
        double e = 0.0D;
        // 红先掷，绿条用它的 e
        if (negativeIndex >= 0) {
            RivenAffixDef redDef = pick(defs, used, random);
            if (redDef == null) {
                // 抽不到红词条则按绿条处理
                negativeIndex = -1;
                b = B_OFF;
            } else {
                used.add(redDef.id());
                redAffix = redAffix(redDef, a, b, 0.0D, lowRed, type, random);
                e = band(bucket(harmfulSeverity(defs, redAffix)));
            }
        }

        double lowGreen = greenLowBand(count, negativeIndex >= 0);
        List<RivenAffix> affixes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (i == negativeIndex) {
                affixes.add(redAffix);
                continue;
            }
            RivenAffixDef def = pick(defs, used, random);
            if (def == null) {
                return false;
            }
            used.add(def.id());
            affixes.add(greenAffix(def, a, b, e, 0.0D, lowGreen, type, random));
        }

        RivenData data = new RivenData(type, pool.id(), RivenLayout.of(count, negativeIndex), affixes, 0, 0);
        data.write(stack);
        return true;
    }

    /** 刷新未锁词条，保留锁定词条与位置。 */
    public static boolean reroll(ItemStack stack, RandomSource random) {
        if (RivenDisplaySnapshot.isDisplay(stack)) return false;
        RivenData old = RivenData.from(stack);
        if (old == null) {
            return false;
        }
        var oldPolarity = RivenPolarity.read(stack);
        if (oldPolarity == null) return false;
        int oldCount = old.affixes().size();
        int lockedCount = old.lockCount();
        if (lockedCount >= oldCount || old.rolls() == Integer.MAX_VALUE) {
            return false;
        }

        RivenPool pool = RivenPoolManager.byId(old.poolId());
        if (pool == null || !pool.supports(old.type())
                || !old.type().equals(WeaponModNbt.readVariantId(stack))
                || !stack.is(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get())) return false;
        List<RivenAffixDef> defs = pool.affixesFor(old.type());
        for (int i = 0; i < oldCount; i++) {
            if (!old.isLocked(i)) continue;
            RivenAffix locked = old.affixes().get(i);
            RivenAffixDef def = findDef(defs, locked.id());
            if (def == null || !locked.attr().equals(def.attr()) || !locked.compute().equals(def.compute())) return false;
        }

        int maxLocked = -1;
        for (int i = 0; i < oldCount; i++) {
            if (old.isLocked(i)) {
                maxLocked = i;
            }
        }
        int minCount = Math.max(MIN_AFFIXES, Math.max(lockedCount, maxLocked + 1));
        if (minCount > MAX_AFFIXES || defs.size() < minCount) {
            return false;
        }
        int count = Math.min(RivenLayout.rollCount(minCount, random), defs.size());
        double a = rollA(count, random);

        // 已锁绿只折算 f，不重掷
        double lockedGreen = lockedGreenQuality(defs, old, count);
        double f = lockedGreen < 0.0D ? 0.0D : band(bucket(lockedGreen));

        // 锁红占用红名额并折算 e
        int lockedHarmful = -1;
        for (int i = 0; i < Math.min(oldCount, count); i++) {
            if (old.isLocked(i) && !old.isBeneficial(i)) {
                lockedHarmful = i;
                break;
            }
        }
        double e = lockedHarmful < 0
                ? 0.0D
                : band(bucket(harmfulSeverity(defs, old.affixes().get(lockedHarmful))));

        List<Integer> freeSlots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (i >= oldCount || !old.isLocked(i)) {
                freeSlots.add(i);
            }
        }
        int negativeIndex = lockedHarmful;
        if (negativeIndex < 0 && !freeSlots.isEmpty()) {
            int picked = rollNegativeIndex(freeSlots.size(), random);
            if (picked >= 0) {
                negativeIndex = freeSlots.get(picked);
            }
        }
        double b = negativeIndex >= 0 ? B_ON : B_OFF;
        double lowRed = redLowBand(count);

        // 锁定词条占住 id
        Set<String> used = new HashSet<>();
        for (int i = 0; i < Math.min(oldCount, count); i++) {
            if (old.isLocked(i)) {
                used.add(old.affixes().get(i).id());
            }
        }

        RivenAffix redAffix = null;
        if (negativeIndex >= 0 && lockedHarmful < 0) {
            RivenAffixDef redDef = pick(defs, used, random);
            if (redDef == null) {
                // 抽不到红则这一槽按绿处理
                negativeIndex = -1;
                b = B_OFF;
            } else {
                used.add(redDef.id());
                // 新红按 e = 0 掷，掷完再折算 e
                redAffix = redAffix(redDef, a, b, f, lowRed, old.type(), random);
                e = band(bucket(harmfulSeverity(defs, redAffix)));
            }
        }

        RivenLayout layout = RivenLayout.of(count, negativeIndex);
        double lowGreen = greenLowBand(count, negativeIndex >= 0);

        List<RivenAffix> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (i < oldCount && old.isLocked(i)) {
                result.add(old.affixes().get(i));
                continue;
            }
            if (i == negativeIndex) {
                result.add(redAffix);
                continue;
            }
            RivenAffixDef def = pick(defs, used, random);
            if (def == null) {
                return false;
            }
            used.add(def.id());
            result.add(greenAffix(def, a, b, e, f, lowGreen, old.type(), random));
        }

        RivenData data = new RivenData(old.type(), old.poolId(), layout, result,
                old.rolls() + 1, old.lockMask());
        data.write(stack);
        RivenPolarity.write(stack, RivenPolarity.reroll(oldPolarity, random));
        return true;
    }

    /** 逐条判定红条位置，全绿返回 -1。 */
    private static int rollNegativeIndex(int count, RandomSource random) {
        double chance = EngineSettings.provider().rivenRollNegativeChance();
        for (int i = 0; i < count; i++) {
            if (random.nextDouble() < chance) {
                return i;
            }
        }
        return -1;
    }

    /** 质量基数 a，每次掷点掷一次。 */
    private static double rollA(int count, RandomSource random) {
        return 0.1D + 0.1D * random.nextInt(A_STEPS) + RivenLayout.chanceOf(count);
    }

    /** 单条抖动 c，20 档取到两端。 */
    private static double rollC(RandomSource random) {
        return C_MIN + C_SPAN * random.nextInt(C_STEPS) / (double) (C_STEPS - 1);
    }

    /** 档位 0..9 映射到 0.1..0.5。 */
    private static double band(int k) {
        return 0.1D + 0.4D * k / (double) BUCKET_STEPS;
    }

    /** 把 [0,1] 量化成 0..9。 */
    private static int bucket(double t) {
        return (int) Math.round(clamp01(t) * BUCKET_STEPS);
    }

    /** 质量落点 D，只 clamp 不归一化。 */
    private static double landing(double a, double b, double e, double f, double c) {
        return clamp(a * b + e * E_WEIGHT - f * E_WEIGHT + c, LANDING_MIN, 1.0D);
    }

    /** 由 D 反算 t，夹回 [0,1]。 */
    private static double toT(double d) {
        return clamp01((d - LANDING_MIN) / LANDING_SPAN);
    }

    /** 该组合能到的最低落点 + 余量，低于它的 D 才可能被推到 0。 */
    private static double greenLowBand(int count, boolean hasRed) {
        double aMin = 0.1D + RivenLayout.chanceOf(count);
        if (!hasRed) {
            return aMin * B_OFF + C_MIN + LOW_SNAP_MARGIN;
        }
        return aMin * B_ON + redFloorE(count) * E_WEIGHT + C_MIN + LOW_SNAP_MARGIN;
    }

    /** 红条最低一档折算出的 e。 */
    private static double redFloorE(int count) {
        double aMin = 0.1D + RivenLayout.chanceOf(count);
        return band(bucket(toT(aMin * B_ON + C_MIN)));
    }

    /** 红条的下窄带阈值，不含 e。 */
    private static double redLowBand(int count) {
        double aMin = 0.1D + RivenLayout.chanceOf(count);
        return aMin * B_ON + C_MIN + LOW_SNAP_MARGIN;
    }

    /** D 落在上下窄带时，50% 概率推到 0 或 1。 */
    private static double snapToExtreme(double d, double lowBand, RandomSource random) {
        if (d > lowBand && d < EXTREME_HIGH) {
            return d;
        }
        if (random.nextDouble() > EXTREME_SNAP) {
            return d >= EXTREME_HIGH ? 1.0D : 0.0D;
        }
        return d;
    }

    /** 抽一条本次未用过的词条。 */
    @Nullable
    private static RivenAffixDef pick(List<RivenAffixDef> defs, Set<String> used, RandomSource random) {
        return pickWeighted(defs, used, random);
    }

    /** 按 chance 加权抽未用过的词条。 */
    @Nullable
    private static RivenAffixDef pickWeighted(List<RivenAffixDef> defs, Set<String> used,
                                              RandomSource random) {
        List<RivenAffixDef> candidates = new ArrayList<>();
        double total = 0.0D;
        for (RivenAffixDef def : defs) {
            if (used.contains(def.id())) {
                continue;
            }
            double chance = def.chance();
            candidates.add(def);
            total += chance;
        }
        if (candidates.isEmpty() || total <= 0.0D) {
            return null;
        }
        double roll = random.nextDouble() * total;
        for (RivenAffixDef candidate : candidates) {
            roll -= candidate.chance();
            if (roll <= 0.0D) {
                return candidate;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 掷一条绿条，数值直接取自 buff 区间。 */
    private static RivenAffix greenAffix(RivenAffixDef def, double a, double b, double e, double f,
                                         double lowBand, net.minecraft.resources.ResourceLocation type, RandomSource random) {
        double c = rollC(random);
        double d = snapToExtreme(landing(a, b, e, f, c), lowBand, random);
        double t = toT(d);
        return build(def, def.buffMin() + def.buffSpan() * t, true, type);
    }

    /** 掷一条红条，数值直接取自 debuff 区间。 */
    private static RivenAffix redAffix(RivenAffixDef def, double a, double b, double f,
                                       double lowBand, net.minecraft.resources.ResourceLocation type, RandomSource random) {
        double c = rollC(random);
        double d = snapToExtreme(landing(a, b, 0.0D, f, c), lowBand, random);
        double t = toT(d);
        return build(def, def.debuffMin() + def.debuffSpan() * t, false, type);
    }

    private static RivenAffix build(RivenAffixDef def, double value, boolean beneficial, net.minecraft.resources.ResourceLocation type) {
        String attr = def.attr();
        return new RivenAffix(def.id(), java.util.Objects.requireNonNull(attr, "riven affix attr"),
                value, beneficial, def.compute());
    }

    /** 已固化的红反算成质量 t。 */
    private static double harmfulSeverity(List<RivenAffixDef> defs, RivenAffix affix) {
        RivenAffixDef def = findDef(defs, affix.id());
        if (def == null) {
            return 0.0D;
        }
        double span = def.debuffSpan();
        if (Math.abs(span) < 1.0E-9D) {
            return 0.0D;
        }
        return clamp01((affix.value() - def.debuffMin()) / span);
    }

    /** 锁定绿条的平均质量，无锁绿返回 -1。 */
    private static double lockedGreenQuality(List<RivenAffixDef> defs, RivenData old, int count) {
        double sum = 0.0D;
        int found = 0;
        int size = Math.min(old.affixes().size(), count);
        for (int i = 0; i < size; i++) {
            if (!old.isLocked(i) || !old.isBeneficial(i)) {
                continue;
            }
            RivenAffix affix = old.affixes().get(i);
            RivenAffixDef def = findDef(defs, affix.id());
            if (def != null) {
                sum += greenQuality(def, affix);
                found++;
            }
        }
        return found == 0 ? -1.0D : sum / found;
    }

    /** 绿条数值离强端的接近度 0..1。 */
    private static double greenQuality(RivenAffixDef def, RivenAffix affix) {
        double span = def.buffSpan();
        if (Math.abs(span) < 1.0E-9D) {
            return 0.0D;
        }
        return clamp01((affix.value() - def.buffMin()) / span);
    }

    private static RivenAffixDef findDef(List<RivenAffixDef> defs, String id) {
        for (RivenAffixDef def : defs) {
            if (def.id().equals(id)) {
                return def;
            }
        }
        return null;
    }

    private static double clamp01(double value) {
        return clamp(value, 0.0D, 1.0D);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(value, max));
    }
}
