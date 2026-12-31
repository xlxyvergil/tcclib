package com.xlxyvergil.xlvlib.workbench.net;

import com.xlxyvergil.xlvlib.workbench.WorkbenchCoreBlockEntity;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * 服务端强化事务：改装件升级。
 *
 * <p>三条不变量：</p>
 * <ol>
 *   <li>物品只在「玩家背包」或「菜单升级栏位」之一——栏位是真实容器槽，关界面由
 *       {@code TeshinShopMenu#removed} 归还，所以这里不需要任何「新建物品」的分支。</li>
 *   <li>价格一律在这里按 {@link FusionUpgradeUtil} 与池的<b>当前值</b>重算并夹紧，
 *       客户端传来的 {@code value} 只是个期望值，越界就静默忽略。</li>
 *   <li>先校验后扣减：{@link WorkbenchCoreBlockEntity#consumePool} 扣成功之后才写物品 NBT，
 *       中间没有可能失败的步骤，不会出现「池扣了但东西没变」。</li>
 * </ol>
 *
 * <p>容器取出（从池灌核心进融合容器）已移除：容器只能作为战利品出售回池。</p>
 */
public final class ShopUpgradeHandler {

    private ShopUpgradeHandler() {
    }

    public static void handle(ServerPlayer player, int action, int value) {
        if (!(player.containerMenu instanceof TeshinShopMenu menu) || !menu.stillValid(player)
                || menu.activeTab() != TeshinShopMenu.TAB_UPGRADE) {
            return;
        }
        // 池只在服务端的那份方块实体上；拿不到就放弃这次事务
        WorkbenchCoreBlockEntity core = menu.blockEntity();
        if (core == null) {
            return;
        }
        if (action != ShopUpgradeC2SPacket.ACTION_UPGRADE) {
            // decode 已经挡过未知动作，这里只是兜底
            return;
        }
        ItemStack stack = menu.upgradeContainer().getItem(0);
        if (stack.isEmpty()) {
            return;
        }
        upgrade(player, menu, core, stack, value);
    }

    /**
     * 改装件升级：{@code value} 是目标等级，夹到 {@code [当前等级, 上限]} 之后才计算差价。
     *
     * <p>消耗取「升到目标等级的总价 − 已经付过的总价」：公式在
     * {@link FusionUpgradeUtil#getUpgradeCost(int, net.minecraft.world.item.Rarity)} 里只有一份，
     * 客户端显示的是同一个差值，所以两边不会对不上。</p>
     */
    private static void upgrade(ServerPlayer player, TeshinShopMenu menu, WorkbenchCoreBlockEntity core,
                                ItemStack stack, int value) {
        if (!FusionUpgradeUtil.isDecomposable(stack)) {
            return;
        }
        FusionData data = FusionData.from(stack);
        int current = data.level();
        int max = data.maxLevel();
        // 已满级 / 不可升级：客户端按钮本来就是灰的，改包过来也什么都不做
        if (max <= current) {
            return;
        }
        int target = Mth.clamp(value, current, max);
        if (target <= current) {
            return;
        }
        int cost = FusionUpgradeUtil.getUpgradeCost(target, data)
                - FusionUpgradeUtil.getUpgradeCost(current, data);
        if (cost <= 0) {
            return;
        }
        if (core.getPool() < cost) {
            player.displayClientMessage(Component.translatable("xlvlib.shop.upgrade.no_pool"), true);
            return;
        }
        // 先扣池（不足会返回 false 且什么都不改），成功了才写等级
        if (!core.consumePool(cost)) {
            return;
        }
        FusionUpgradeUtil.setLevel(stack, target);
        // 费用按内部 target 计算、写入的 NBT 也是内部值；只有完成消息里的等级用显示值
        int displayTarget = FusionData.from(stack).displayLevel();
        // 升完就归位：玩家点完按钮通常就完事了，东西留在栏位里还得再手动拿一次
        returnToInventory(player, menu);
        menu.broadcastChanges();
        player.getInventory().setChanged();
        player.displayClientMessage(
                Component.translatable("xlvlib.shop.upgrade.done", displayTarget, cost), true);
    }

    /**
     * 事务成功后把栏位里的东西还回玩家背包（放不下就掉在脚下，绝不静默销毁）。
     *
     * <p>「升级」点完就结束，物品留在栏位反而要多一步手动取回；
     * 直接归位还能把栏位腾空，下次放东西不用先清。</p>
     */
    private static void returnToInventory(ServerPlayer player, TeshinShopMenu menu) {
        ItemStack stack = menu.upgradeContainer().getItem(0);
        if (stack.isEmpty()) {
            return;
        }
        menu.upgradeContainer().setItem(0, ItemStack.EMPTY);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
