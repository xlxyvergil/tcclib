package com.xlxyvergil.xlvlib.workbench.net;

import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 服务端出售事务：放入出售区 / 退回背包 / 一次性卖掉 / 整份列表同步。
 *
 * <p>这里最重要的一条不变量是「物品只可能待在两个地方之一」：玩家背包，或者本菜单服务端的
 * {@link TeshinShopMenu#saleList()}。<b>不</b>存在「客户端选中、服务端记下标」的中间态，
 * 所以关界面、被别的模组搬动背包、中途死亡都不会产生幽灵条目，也没有复制面。</p>
 *
 * <p>出售区是动态列表，没有格数也就没有「已满」分支：每次增删都把整份列表发给客户端，
 * 客户端只是照着画。</p>
 *
 * <p>价格一律由服务端按 {@link FusionUpgradeUtil#sellValue(ItemStack)} 现算：客户端只是发
 * 「第几项」，改包最多让自己卖错物品，换不到更多内融核心。</p>
 */
public final class ShopSellHandler {

    /** 可放入出售区的背包下标上限：只允许主背包 + 快捷栏（Inventory 0..35），不含护甲 / 副手。 */
    private static final int MAX_ADD_INDEX = 35;

    private ShopSellHandler() {
    }

    public static void handle(ServerPlayer player, int action, int index) {
        if (!(player.containerMenu instanceof TeshinShopMenu menu) || !menu.stillValid(player)
                || menu.activeTab() != TeshinShopMenu.TAB_SELL) {
            return;
        }
        // 同步请求只是「把当前列表发给我」：既不碰池，也不依赖方块实体，所以先于下面的判空处理
        if (action == ShopSellC2SPacket.ACTION_SYNC) {
            WorkbenchNet.sendSaleList(player, menu.saleList());
            return;
        }
        // 池只在服务端的那份方块实体上；客户端之类拿不到就直接放弃这次事务
        if (menu.blockEntity() == null) {
            return;
        }
        switch (action) {
            case ShopSellC2SPacket.ACTION_ADD -> add(player, menu, index);
            case ShopSellC2SPacket.ACTION_REMOVE -> remove(player, menu, index);
            case ShopSellC2SPacket.ACTION_SELL -> sell(player, menu);
            default -> {
                // decode 已经挡过未知动作，这里只是兜底
            }
        }
    }

    /** 背包 → 出售区。不可分解的物品静默忽略（右键点普通物品不该有红字噪音）。 */
    private static void add(ServerPlayer player, TeshinShopMenu menu, int index) {
        if (index < 0 || index > MAX_ADD_INDEX) {
            return;
        }
        Inventory inventory = player.getInventory();
        ItemStack stack = inventory.getItem(index);
        // 只问「能换多少内融核心」：sellValue 内部已经区分了可升级改装件（按等级公式）
        // 与内融容器（按容器内已存核心数），空容器与不可升级物品都返回 0。
        if (FusionUpgradeUtil.sellValue(stack) <= 0) {
            return;
        }
        // 列表无上限：直接追加，这里没有也永远不会有「已满」分支
        menu.saleList().add(stack.copy());
        inventory.setItem(index, ItemStack.EMPTY);
        menu.broadcastChanges();
        inventory.setChanged();
        WorkbenchNet.sendSaleList(player, menu.saleList());
    }

    /** 出售区 → 背包。{@code index} 是列表下标；背包放不下就丢在脚下，绝不静默销毁。 */
    private static void remove(ServerPlayer player, TeshinShopMenu menu, int index) {
        List<ItemStack> sale = menu.saleList();
        if (index < 0 || index >= sale.size()) {
            return;
        }
        ItemStack stack = sale.remove(index);
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        player.getInventory().setChanged();
        menu.broadcastChanges();
        WorkbenchNet.sendSaleList(player, sale);
    }

    /** 一次卖掉出售区全部内容：先算总额，再原子清空 + 入池。 */
    private static void sell(ServerPlayer player, TeshinShopMenu menu) {
        List<ItemStack> sale = menu.saleList();
        long total = 0L;
        int count = 0;
        for (ItemStack stack : sale) {
            if (stack.isEmpty()) {
                continue;
            }
            int value = FusionUpgradeUtil.sellValue(stack);
            if (value <= 0) {
                // 被别的途径塞进来的非法物：跳过并原地保留，不销毁、也不算钱
                continue;
            }
            total += (long) value * stack.getCount();
            count += stack.getCount();
        }
        if (count <= 0 || total <= 0L) {
            player.displayClientMessage(Component.translatable("xlvlib.shop.sell.none"), true);
            return;
        }
        // 池只进不出且饱和到 Long.MAX_VALUE。池顶到上限时整单拒绝：
        // 卖掉却进不了池等于吞物品，宁可什么都不做
        if (total > Long.MAX_VALUE - menu.blockEntity().getPool()) {
            return;
        }

        // 原子：移除所有计入的项，再加池。中间没有可能失败的步骤，不会出现「东西没了钱没到」
        sale.removeIf(stack -> FusionUpgradeUtil.sellValue(stack) > 0);
        menu.blockEntity().addPool(total);
        player.getInventory().setChanged();
        menu.broadcastChanges();
        WorkbenchNet.sendSaleList(player, sale);

        player.displayClientMessage(
                Component.translatable("xlvlib.shop.sell.done", count, total), true);
        // 复用购买的结果包：客户端据此清本地缓存 / 刷新（出售页只需把滚动位置归零）
        WorkbenchNet.sendShopResult(player);
    }
}
