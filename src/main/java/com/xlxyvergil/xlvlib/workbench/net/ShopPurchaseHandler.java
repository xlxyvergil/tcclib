package com.xlxyvergil.xlvlib.workbench.net;

import com.xlxyvergil.xlvlib.recipe.ShopCatalogManager;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端购买事务：校验 → 按货币分组算总价 → 数货币 → 模拟背包容量 → 扣货币 → 发货。
 *
 * <p>全程在同一 tick 内完成。扣货币一定发生在发货之前，且扣货币只会让背包更空，
 * 因此「模拟时放得下」在扣货之后依然成立；不会出现扣了货币却发不出货的情况。</p>
 *
 * <p>价格与货币来自数据包（{@link ShopCatalogManager}），客户端只发「商品 id + 数量」。
 * 同一个购物车里可以混用多种货币：先按货币分别校验余额，全部够才逐种扣款。</p>
 */
public final class ShopPurchaseHandler {

    private ShopPurchaseHandler() {
    }

    public static void buy(ServerPlayer player, List<ShopBuyC2SPacket.Line> lines) {
        if (!(player.containerMenu instanceof TeshinShopMenu menu) || !menu.stillValid(player)
                || !menu.buyTabActive()) {
            return;
        }
        if (lines == null || lines.isEmpty() || lines.size() > ShopBuyC2SPacket.MAX_LINES) {
            return;
        }

        // 同一商品合并；数量只要求为正且不超过单行上限
        Map<ResourceLocation, Integer> merged = new LinkedHashMap<>();
        for (ShopBuyC2SPacket.Line line : lines) {
            int count = line.count();
            if (count <= 0 || count > ShopBuyC2SPacket.MAX_COUNT_PER_LINE) {
                return;
            }
            var candidate = ShopCatalogManager.byId(line.entryId());
            if (candidate == null || !candidate.shopId().equals(menu.activeShop())) {
                return;
            }
            long sum = (long) merged.getOrDefault(line.entryId(), 0) + count;
            if (sum > ShopBuyC2SPacket.MAX_COUNT_PER_LINE) {
                return;
            }
            merged.put(line.entryId(), (int) sum);
        }
        if (merged.isEmpty()) {
            return;
        }

        // 按货币分组算总价，同时造好出货栈
        Map<Item, Long> totals = new LinkedHashMap<>();
        List<ItemStack> results = new ArrayList<>(merged.size());
        for (Map.Entry<ResourceLocation, Integer> line : merged.entrySet()) {
            ShopCatalogManager.Entry entry = ShopCatalogManager.byId(line.getKey());
            if (entry == null || !entry.shopId().equals(menu.activeShop())) {
                return;
            }
            totals.merge(entry.currency(), (long) entry.price() * line.getValue(), Long::sum);
            results.add(entry.stack().copyWithCount(line.getValue()));
        }

        // 每种货币都要够：不够就整单拒绝，不扣任何东西
        for (Map.Entry<Item, Long> total : totals.entrySet()) {
            long amount = total.getValue();
            if (amount <= 0L || amount > Integer.MAX_VALUE) {
                return;
            }
            if (countCurrency(player, total.getKey()) < amount) {
                fail(player, Component.translatable("xlvlib.shop.not_enough",
                        new ItemStack(total.getKey()).getHoverName(), amount));
                return;
            }
        }

        if (!canFit(player, results)) {
            fail(player, Component.translatable("xlvlib.shop.full"));
            return;
        }

        for (Map.Entry<Item, Long> total : totals.entrySet()) {
            removeCurrency(player, total.getKey(), (int) (long) total.getValue());
        }
        Inventory inventory = player.getInventory();
        for (ItemStack stack : results) {
            inventory.add(stack);
        }
        player.containerMenu.broadcastChanges();
        inventory.setChanged();

        player.displayClientMessage(Component.translatable("xlvlib.shop.bought",
                describeTotals(totals)), true);
        WorkbenchNet.sendShopResult(player);
    }

    /** 把「货币 → 总价」拼成一行可读文本：单货币时保持原来的「N 货币名」格式。 */
    private static String describeTotals(Map<Item, Long> totals) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<Item, Long> total : totals.entrySet()) {
            if (builder.length() > 0) {
                builder.append(" + ");
            }
            builder.append(total.getValue()).append(" ")
                    .append(new ItemStack(total.getKey()).getHoverName().getString());
        }
        return builder.toString();
    }

    private static void fail(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    /** 玩家背包里某种货币的数量。 */
    private static int countCurrency(ServerPlayer player, Item currency) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(currency)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 从背包里扣掉指定数量的某种货币（调用方已确认够）。 */
    private static void removeCurrency(ServerPlayer player, Item currency, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(currency)) {
                int take = Math.min(stack.getCount(), remaining);
                stack.shrink(take);
                remaining -= take;
            }
        }
    }

    /**
     * 在背包副本上模拟 {@link Inventory#add(ItemStack)}：先并入未满的同类堆，再占空槽。
     * 模拟只会比真实更保守，不会更乐观。
     */
    private static boolean canFit(ServerPlayer player, List<ItemStack> results) {
        Inventory inventory = player.getInventory();
        List<ItemStack> slots = new ArrayList<>(inventory.getContainerSize());
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            slots.add(inventory.getItem(i).copy());
        }
        for (ItemStack result : results) {
            int remaining = result.getCount();
            for (ItemStack slot : slots) {
                if (remaining <= 0) {
                    break;
                }
                if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, result)) {
                    int space = slot.getMaxStackSize() - slot.getCount();
                    if (space > 0) {
                        int moved = Math.min(space, remaining);
                        slot.grow(moved);
                        remaining -= moved;
                    }
                }
            }
            while (remaining > 0) {
                int free = -1;
                for (int i = 0; i < slots.size(); i++) {
                    if (slots.get(i).isEmpty()) {
                        free = i;
                        break;
                    }
                }
                if (free < 0) {
                    return false;
                }
                int moved = Math.min(result.getMaxStackSize(), remaining);
                slots.set(free, result.copyWithCount(moved));
                remaining -= moved;
            }
        }
        return true;
    }
}
