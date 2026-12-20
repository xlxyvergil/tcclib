package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：强化页唯一的事务（把改装件升到某一级）。
 *
 * <p>只传「动作 + 期望等级」：价格一律由服务端按 {@code FusionUpgradeUtil} 与池的当前值
 * 重新计算并夹紧，客户端改数字换不到便宜。</p>
 *
 * <p>容器取出已经移除，动作枚举只剩 {@link #ACTION_UPGRADE}；保留 {@code action} 字段是为了
 * 与 {@link ShopSellC2SPacket} 的载荷形状一致，将来加动作不必再动协议。</p>
 *
 * <p>1.21.1 的 NeoForge 没有 1.20.1 那种「单通道 + 编号注册」的网络模型：本载荷自带
 * {@link CustomPacketPayload.Type} 与 {@link StreamCodec}，由 {@code WorkbenchNet#register}
 * 统一登记；与其它商店包共用同一个协议版本号。</p>
 */
public record ShopUpgradeC2SPacket(int action, int value) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ShopUpgradeC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "shop_upgrade"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopUpgradeC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopUpgradeC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopUpgradeC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopUpgradeC2SPacket packet) {
                    packet.encode(buf);
                }
            };

    /** 把升级栏位里的改装件升到 {@code value} 级。 */
    public static final int ACTION_UPGRADE = 0;

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.value);
    }

    public static ShopUpgradeC2SPacket decode(RegistryFriendlyByteBuf buf) {
        int action = buf.readVarInt();
        int value = buf.readVarInt();
        // 与其它包同一套结构校验：动作不在枚举内就直接拒包
        if (action != ACTION_UPGRADE) {
            throw new IllegalArgumentException("shop upgrade packet has unknown action " + action);
        }
        return new ShopUpgradeC2SPacket(action, value);
    }

    /**
     * 1.21.1 的载荷处理器签名是 {@code handle(T, IPayloadContext)}；
     * 默认在 {@code HandlerThread.MAIN} 上执行，等价于旧版 {@code enqueueWork} 之后的状态。
     */
    public static void handle(ShopUpgradeC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ShopUpgradeHandler.handle(player, packet.action(), packet.value());
            }
        });
    }
}
