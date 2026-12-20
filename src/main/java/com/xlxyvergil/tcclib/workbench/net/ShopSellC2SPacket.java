package com.xlxyvergil.tcclib.workbench.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：出售页的四种操作（放上一件 / 退回一件 / 全部卖掉 / 请求整份列表）。
 *
 * <p>只传「动作 + 位置」，物品与价格一律由服务端按 {@code FusionUpgradeUtil} 重新判定，
 * 客户端改数字也换不到更多内融核心。几种操作合成一个包，是因为它们都属于同一张界面的
 * 同一段事务，拆成几个包只会让协议版本号更频繁地跳。</p>
 */
public record ShopSellC2SPacket(int action, int index) {

    /** 把背包槽 {@code index}（Inventory 索引 0..35）里的改装件放入出售区。 */
    public static final int ACTION_ADD = 0;
    /** 把出售区列表第 {@code index} 项退回背包（下标即列表位置，不再是容器槽位）。 */
    public static final int ACTION_REMOVE = 1;
    /** 出售出售区全部内容（{@code index} 无意义，传 0）。 */
    public static final int ACTION_SELL = 2;
    /** 客户端请求服务端把当前出售区列表整份发过来（打开界面 / 重建界面时用，{@code index} 传 0）。 */
    public static final int ACTION_SYNC = 3;

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.index);
    }

    public static ShopSellC2SPacket decode(FriendlyByteBuf buf) {
        int action = buf.readVarInt();
        int index = buf.readVarInt();
        // 与 ShopBuyC2SPacket.decode 同一套结构校验：动作不在枚举内就直接拒包
        if (action < ACTION_ADD || action > ACTION_SYNC) {
            throw new IllegalArgumentException("shop sell packet has unknown action " + action);
        }
        return new ShopSellC2SPacket(action, index);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ShopSellC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ShopSellHandler.handle(player, packet.action(), packet.index());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
