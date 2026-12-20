package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：出售页的四种操作（放上一件 / 退回一件 / 全部卖掉 / 请求整份列表）。
 *
 * <p>只传「动作 + 位置」，物品与价格一律由服务端按 {@code FusionUpgradeUtil} 重新判定，
 * 客户端改数字也换不到更多内融核心。四种操作合成一个载荷，是因为它们都属于同一张界面的
 * 同一段事务，拆成四个载荷只会让协议版本号更频繁地跳。</p>
 *
 * <p>1.21.1 的 NeoForge 没有 1.20.1 那种「单通道 + 编号注册」的网络模型：本载荷自带
 * {@link CustomPacketPayload.Type} 与 {@link StreamCodec}，由 {@code WorkbenchNet#register}
 * 统一登记；与购买包共用同一个协议版本号。</p>
 */
public record ShopSellC2SPacket(int action, int index) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ShopSellC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "shop_sell"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopSellC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopSellC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopSellC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopSellC2SPacket packet) {
                    packet.encode(buf);
                }
            };

    /** 把背包槽 {@code index}（Inventory 索引 0..35）里的改装件放入出售区。 */
    public static final int ACTION_ADD = 0;
    /** 把出售区列表第 {@code index} 项退回背包（下标即列表位置，不再是容器槽位）。 */
    public static final int ACTION_REMOVE = 1;
    /** 出售出售区全部内容（{@code index} 无意义，传 0）。 */
    public static final int ACTION_SELL = 2;
    /** 客户端请求服务端把当前出售区列表整份发过来（打开界面 / 重建界面时用，{@code index} 传 0）。 */
    public static final int ACTION_SYNC = 3;

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.action);
        buf.writeVarInt(this.index);
    }

    public static ShopSellC2SPacket decode(RegistryFriendlyByteBuf buf) {
        int action = buf.readVarInt();
        int index = buf.readVarInt();
        // 与 ShopBuyC2SPacket.decode 同一套结构校验：动作不在枚举内就直接拒包
        if (action < ACTION_ADD || action > ACTION_SYNC) {
            throw new IllegalArgumentException("shop sell packet has unknown action " + action);
        }
        return new ShopSellC2SPacket(action, index);
    }

    /**
     * 1.21.1 的载荷处理器签名是 {@code handle(T, IPayloadContext)}；
     * 默认在 {@code HandlerThread.MAIN} 上执行，等价于旧版 {@code enqueueWork} 之后的状态。
     */
    public static void handle(ShopSellC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ShopSellHandler.handle(player, packet.action(), packet.index());
            }
        });
    }
}
