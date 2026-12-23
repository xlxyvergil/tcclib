package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 改装件安装准入的只读上下文（通用、中性，不解释任何具体业务规则）。
 *
 * <p>{@code TeshinModSession.canInstall} 在原有全部准入检查通过之后构造本上下文并交给
 * {@link WeaponModInstallRules}；注册的校验器只能读取快照，不能借它改动武器或视图。</p>
 *
 * <p>防御性副本：{@code weapon} / {@code candidate} / {@code currentSlots} 里每个非空栈在构造时
 * 都复制一份，槽位列表本身不可变；需要拿某格栈时用 {@link #slot(int)} 再取副本。
 * {@code currentSlots} 的长度等于 {@code WeaponMods.slotCount()}，按全局 ordinal 排列，包含目标槽的旧卡。</p>
 *
 * @param weapon       当前绑定的武器栈（构造时复制）
 * @param ordinal      目标改装位的全局序号
 * @param group        目标槽组 id（由 ordinal 解析）
 * @param index        目标槽在所属槽组内的下标
 * @param candidate    待放入的候选改装件（构造时已是数量 1 的合法改装件，副本）
 * @param currentSlots 当前全部改装位的快照（只读，按 ordinal 排列，含目标槽旧卡）
 * @param viewer       当前查看者（会话所属玩家；离线/测试上下文可为 null）
 */
public record WeaponModInstallContext(
        ItemStack weapon,
        int ordinal,
        ResourceLocation group,
        int index,
        ItemStack candidate,
        List<ItemStack> currentSlots,
        @Nullable Player viewer) {

    public WeaponModInstallContext {
        weapon = weapon == null || weapon.isEmpty() ? ItemStack.EMPTY : weapon.copy();
        candidate = candidate == null || candidate.isEmpty() ? ItemStack.EMPTY : candidate.copy();
        List<ItemStack> snapshot = new ArrayList<>();
        if (currentSlots != null) {
            for (ItemStack stack : currentSlots) {
                snapshot.add(stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
            }
        }
        currentSlots = Collections.unmodifiableList(snapshot);
    }

    /** 防御性副本：返回内部武器栈的独立拷贝，扩展校验器修改它不会污染后续校验器或真实物品。 */
    @Override
    public ItemStack weapon() {
        return this.weapon.isEmpty() ? ItemStack.EMPTY : this.weapon.copy();
    }

    /** 防御性副本：返回候选件的独立拷贝，扩展校验器修改它不会污染后续校验器或真实物品。 */
    @Override
    public ItemStack candidate() {
        return this.candidate.isEmpty() ? ItemStack.EMPTY : this.candidate.copy();
    }

    /** 防御性副本：逐格拷贝为不可变列表，扩展校验器修改栈/列表不会污染后续校验器或真实物品。 */
    @Override
    public List<ItemStack> currentSlots() {
        List<ItemStack> copy = new ArrayList<>(this.currentSlots.size());
        for (ItemStack stack : this.currentSlots) {
            copy.add(stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        return Collections.unmodifiableList(copy);
    }

    /** 当前改装位总数（{@code currentSlots} 的长度）。 */
    public int slotCount() {
        return this.currentSlots.size();
    }

    /** 取第 {@code ordinal} 个改装位当前卡的只读副本；越界或空格返回 {@link ItemStack#EMPTY}。 */
    public ItemStack slot(int ordinal) {
        if (ordinal < 0 || ordinal >= this.currentSlots.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = this.currentSlots.get(ordinal);
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }
}
