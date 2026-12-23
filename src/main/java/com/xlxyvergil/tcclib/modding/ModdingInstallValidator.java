package com.xlxyvergil.tcclib.modding;

import com.xlxyvergil.tcclib.fusion.FusionData;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * TCC 注册到 TCCLib {@code WeaponModInstallRules} 的改装容量安装校验器（优先级 {@value #PRIORITY}）。
 *
 * <p>只读取 {@link WeaponModInstallContext} 的只读快照并计算，永不修改武器、NBT 或视图；任何异常由
 * TCCLib 统一按拒绝处理。规则（PLAN 4 / 7.2）：</p>
 * <ol>
 *   <li>只对 TCC 三个已知槽组的新增/替换生效；第三方数据包加入的未知槽组完全放行（不归 TCC 管，不破坏其安装）。</li>
 *   <li>只对 {@code tcc} 命名空间定义的改装件计费；非 TCC 卡豁免（actual = 0），但仍受所在武器其他槽位已用是否超上限约束。</li>
 *   <li>TCC 卡元数据缺失/非法：候选 → 拒绝；已有 TCC 卡（含目标旧卡）→ 拒绝（fail-closed）。</li>
 *   <li>候选卡必须用目标槽组/目标 index 的当前极性结算；其他所有计入槽位 actual 之和（不含目标旧卡）+
 *       候选在目标槽的 actual = finalUsed，仅当 {@code finalUsed <= capacity} 才放行。</li>
 *   <li>上限 = 状态催化 ? 60 : 30；武器 TCC 状态损坏/只读或 {@code tcclib_mods} 不可写 → 拒绝。</li>
 *   <li>赋值槽（{@code tcc:arcane}）新 actual 恒为 0，但仍受其他槽已用是否超上限约束。</li>
 *   <li>卸载不经过本校验器；旧超容武器已有卡照常生效，仅拦新增/替换后仍超容的放入。</li>
 * </ol>
 */
public final class ModdingInstallValidator {

    /** 在 TCCLib 校验器链中的优先级（数值越小越先）。 */
    public static final int PRIORITY = 100;

    private ModdingInstallValidator() {
    }

    /**
     * 校验一次放入是否满足 TCC 容量规则。
     *
     * @param context TCCLib 提供的只读安装上下文（{@code currentSlots} 长度 = 当前改装位总数，含目标槽旧卡）
     * @return {@code true} 仅当本次放入后计入总消耗不超过上限且候选/已有 TCC 元数据均合法
     */
    public static boolean canInstall(@Nullable WeaponModInstallContext context) {
        if (context == null) {
            return false;
        }
        ItemStack weapon = context.weapon();
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        int slotCount = WeaponMods.slotCount();
        if (context.slotCount() != slotCount) {
            return false;
        }
        int ordinal = context.ordinal();
        if (ordinal < 0 || ordinal >= slotCount) {
            return false;
        }
        WeaponModSlotGroup targetGroup = WeaponModSlots.groupOfOrdinal(ordinal);
        if (targetGroup == null) {
            return false;
        }
        ResourceLocation targetGroupId = targetGroup.id();
        int targetIndex = WeaponModSlots.indexInGroup(ordinal);
        if (targetIndex < 0 || !targetGroupId.equals(context.group()) || context.index() != targetIndex) {
            return false;
        }
        ItemStack candidate = context.candidate();
        if (candidate == null || candidate.isEmpty()) {
            return false;
        }
        // 第三方未知槽组：不参与 TCC 容量规则，完全放行（沿用 TCCLib 原有准入结论）
        if (!ModdingSlots.isKnownGroup(targetGroupId)) {
            return true;
        }
        if (!WeaponMods.isWritable(weapon)) {
            return false;
        }
        WeaponModdingState state = ModdingStateNbt.read(weapon);
        if (!state.isValid()) {
            return false;
        }
        // 用 TCCLib 提供的实时槽视图（含目标槽旧卡）逐 ordinal 汇总现有卡
        ModdingCapacity.Summary summary = ModdingCapacity.summarize(weapon, context.currentSlots());
        if (!summary.stateValid() || summary.hasInvalidMetadata()) {
            return false;
        }
        // 其他所有计入槽位 actual 之和：排除目标槽旧卡（替换时不计旧卡，旧卡自然被候选替代）
        long othersUsed = 0L;
        for (int i = 0; i < slotCount; i++) {
            if (i == ordinal) {
                continue;
            }
            ModdingCapacity.SlotQuote quote = summary.quote(i);
            if (quote.countsTowardCapacity()) {
                othersUsed = ModdingCapacity.saturatedAdd(othersUsed, quote.actual());
            }
        }
        // 候选卡在目标组/index 的权威极性下结算
        ModdingMetadataResolver.Resolution resolution = ModdingMetadataResolver.resolve(candidate);
        if (resolution.isMissingMetadata()) {
            return false;
        }
        long candidateActual = 0L;
        if (resolution.isValid()) {
            boolean participates = ModdingSlots.isCountedGroup(targetGroupId);
            if (participates) {
                int groupIndex = ModdingSlots.groupIndex(targetGroupId);
                ModdingPolarity slotPolarity = state.polarity(groupIndex, targetIndex);
                ModdingMetadata meta = resolution.metadata();
                int capacityRank = Math.max(0, FusionData.from(candidate).level()) + 1;
                long base = ModdingCapacity.baseCost(meta, capacityRank);
                candidateActual = ModdingCapacity.quote(base, meta.polarity(), slotPolarity, true).actual();
            }
            // tcc:arcane：candidateActual 恒为 0，仍受 othersUsed <= capacity 约束
        }
        // 非 TCC 豁免候选：candidateActual = 0，同样受其他槽已用约束（超容武器放零耗卡也拒绝）
        long finalUsed = ModdingCapacity.saturatedAdd(othersUsed, candidateActual);
        return finalUsed <= summary.capacity();
    }
}
