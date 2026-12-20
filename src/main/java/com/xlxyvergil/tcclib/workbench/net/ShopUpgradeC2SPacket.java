package com.xlxyvergil.tcclib.workbench.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：强化页唯一的事务（把改装件升到某一级）。
 *
 * <p>只传「动作 + 期望等级」：价格一律由服务端按 {@code FusionUpgradeUtil} 与池的当前值
 * 重新计算并夹紧，客户端改数字换不到便宜。</p>
 *
 * <p>容器取出已经移除，动作枚举只剩 {@link #ACTION_UPGRADE}；保留 {@code action} 字段是为了
 * 与 {@link ShopSellC2SPacket} 的载荷形状一致，将来加动作不必再动协议。</p>
 */
public record ShopUpgradeC2SPacket(int action, int value) {

    /** 把升级栏位里的改装件升到 {@code value} 级。 */
    public static final int ACTION_UPGRADE = 0;

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.value);
    }

    public static ShopUpgradeC2SPacket decode(FriendlyByteBuf buf) {
        int action = buf.readVarInt();
        int value = buf.readVarInt();
        // 与其它包同一套结构校验：动作不在枚举内就直接拒包
        if (action != ACTION_UPGRADE) {
            throw new IllegalArgumentException("shop upgrade packet has unknown action " + action);
        }
        return new ShopUpgradeC2SPacket(action, value);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ShopUpgradeC2SPacket packet = this;
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ShopUpgradeHandler.handle(player, packet.action(), packet.value());
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
