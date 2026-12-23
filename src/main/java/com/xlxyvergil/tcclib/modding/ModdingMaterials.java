package com.xlxyvergil.tcclib.modding;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * TCC 改装材料的统一统计/扣除口径（PLAN 4 / 6.3；服务端权威，客户端可复用同一统计做按钮可用态）。
 *
 * <p>只认玩家主背包 + 快捷栏的 {@code Inventory.items}（固定 36 格：0..8 快捷栏、9..35 主背包），
 * 即使传入的列表更长也只检查前 {@value #MAIN_INVENTORY_SLOTS} 格；不数盔甲、副手数组、光标携带物、
 * 工作台菜单栏位或其他容器。每次只扣 1 个，优先第一个匹配栈；扣空后该格显式置为
 * {@link ItemStack#EMPTY}。生存与创造同口径。纯只读统计，不访问注册表。</p>
 */
public final class ModdingMaterials {

    /** 主背包 + 快捷栏格数（{@code Inventory.items}）。 */
    public static final int MAIN_INVENTORY_SLOTS = 36;

    private ModdingMaterials() {
    }

    /**
     * 统计前 {@value #MAIN_INVENTORY_SLOTS} 格中指定物品的总数；{@code null} 列表/物品返回 0。
     * 用 long 求和避免异常堆叠数溢出。
     */
    public static long count(@Nullable List<ItemStack> mainItems, @Nullable Item item) {
        if (mainItems == null || item == null) {
            return 0L;
        }
        int limit = Math.min(mainItems.size(), MAIN_INVENTORY_SLOTS);
        long total = 0L;
        for (int i = 0; i < limit; i++) {
            ItemStack stack = mainItems.get(i);
            if (stack != null && !stack.isEmpty() && stack.is(item)) {
                total += Math.max(0, stack.getCount());
            }
        }
        return total;
    }

    /**
     * 从第 {@value #MAIN_INVENTORY_SLOTS} 格内扣除 1 个指定物品：优先第一个匹配栈，数量减 1，
     * 扣空后把该格显式置为 {@link ItemStack#EMPTY}。找不到返回 false（不改任何格）。
     */
    public static boolean consumeOne(@Nullable List<ItemStack> mainItems, @Nullable Item item) {
        if (mainItems == null || item == null) {
            return false;
        }
        int limit = Math.min(mainItems.size(), MAIN_INVENTORY_SLOTS);
        for (int i = 0; i < limit; i++) {
            ItemStack stack = mainItems.get(i);
            if (stack != null && !stack.isEmpty() && stack.is(item) && stack.getCount() > 0) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    mainItems.set(i, ItemStack.EMPTY);
                }
                return true;
            }
        }
        return false;
    }
}
