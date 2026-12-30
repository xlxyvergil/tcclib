package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：下发服务端当前有效的裂罅碎银条目（物品 + 变体 + 权重），供 JEI 显示
 * 「使用后能获得什么 + 对应概率」。空表也发送（清空客户端旧快照）。
 *
 * <p><b>1.21.1 线格式</b>（{@link RegistryFriendlyByteBuf}）：</p>
 * <pre>
 * VarInt count + count × [ ResourceLocation item | ResourceLocation variant | VarInt weight ]
 * </pre>
 * 条目上限 {@link #MAX_ENTRIES}，权重必须为正整数。
 */
public final class RiftSilverSyncS2CPacket implements CustomPacketPayload {

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 10_000;

    public static final Type<RiftSilverSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "sync_rift_silver"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RiftSilverSyncS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public RiftSilverSyncS2CPacket decode(final RegistryFriendlyByteBuf buffer) {
                    final int count = buffer.readVarInt();
                    if (count < 0 || count > MAX_ENTRIES) {
                        throw new DecoderException("裂罅碎银同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
                    }
                    final List<RiftSilverSynced.Entry> entries = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        final ResourceLocation item = buffer.readResourceLocation();
                        final ResourceLocation variant = buffer.readResourceLocation();
                        final int weight = buffer.readVarInt();
                        if (weight <= 0) {
                            throw new DecoderException("裂罅碎银同步包权重非法：" + weight);
                        }
                        entries.add(new RiftSilverSynced.Entry(item, variant, weight));
                    }
                    return new RiftSilverSyncS2CPacket(entries);
                }

                @Override
                public void encode(final RegistryFriendlyByteBuf buffer, final RiftSilverSyncS2CPacket packet) {
                    final List<RiftSilverSynced.Entry> entries = packet.entries();
                    if (entries.size() > MAX_ENTRIES) {
                        throw new EncoderException("裂罅碎银同步包条目过多：" + entries.size() + "（上限 " + MAX_ENTRIES + "）");
                    }
                    buffer.writeVarInt(entries.size());
                    for (RiftSilverSynced.Entry entry : entries) {
                        buffer.writeResourceLocation(entry.item());
                        buffer.writeResourceLocation(entry.variant());
                        buffer.writeVarInt(entry.weight());
                    }
                }
            };

    private final List<RiftSilverSynced.Entry> entries;

    public RiftSilverSyncS2CPacket(List<RiftSilverSynced.Entry> entries) {
        this.entries = List.copyOf(entries == null ? List.of() : entries);
    }

    public List<RiftSilverSynced.Entry> entries() {
        return entries;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 客户端处理入口：整体替换客户端快照（不触碰任何客户端专属类型）。 */
    public static void handle(final RiftSilverSyncS2CPacket packet, final IPayloadContext context) {
        RiftSilverSynced.apply(packet.entries());
    }
}
