package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端 → 服务端：购买购物车里的商品。
 *
 * <p>只传「商品配方 id + 数量」：价格、货币、出货物品一律由服务端按
 * {@code ShopCatalogManager}（数据包）重新查表，客户端改数字也买不到便宜货。</p>
 *
 * <p>不再传目录下标：数据包的排序规则可能随版本调整，按下标发等于把
 * 客户端与服务端的两份列表强行绑定；按 id 发则天然对齐。</p>
 */
public record ShopBuyC2SPacket(List<Line> lines) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ShopBuyC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "shop_buy"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopBuyC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopBuyC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopBuyC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopBuyC2SPacket packet) {
                    packet.encode(buf);
                }
            };

    /** 单行数量上限：玩法层面的夹紧（正常交易到不了这个数）。 */
    public static final int MAX_COUNT_PER_LINE = 9999;

    /**
     * 单包最多行数：只是结构校验。商品总数由数据包决定、两端可能不同步，
     * 所以不能像以前那样拿目录长度当上限。
     */
    public static final int MAX_LINES = 64;

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Line(ResourceLocation entryId, int count) {

        public void encode(RegistryFriendlyByteBuf buf) {
            buf.writeResourceLocation(this.entryId);
            buf.writeVarInt(this.count);
        }

        public static Line decode(RegistryFriendlyByteBuf buf) {
            return new Line(buf.readResourceLocation(), buf.readVarInt());
        }
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.lines.size());
        for (Line line : this.lines) {
            line.encode(buf);
        }
    }

    public static ShopBuyC2SPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_LINES) {
            throw new IllegalArgumentException("shop buy packet has " + size + " lines, max is " + MAX_LINES);
        }
        List<Line> decoded = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            decoded.add(Line.decode(buf));
        }
        return new ShopBuyC2SPacket(List.copyOf(decoded));
    }

    /**
     * 1.21.1 的载荷处理器签名是 {@code handle(T, IPayloadContext)}；
     * 默认在 {@code HandlerThread.MAIN} 上执行，等价于旧版 {@code enqueueWork} 之后的状态。
     */
    public static void handle(ShopBuyC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ShopPurchaseHandler.buy(player, packet.lines());
            }
        });
    }
}
