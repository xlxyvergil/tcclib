package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：下发服务端当前有效的裂罅碎银条目（物品 + 变体 + 权重），供 JEI 显示
 * 「使用后能获得什么 + 对应概率」。空表也发送（清空客户端旧快照）。
 *
 * <p><b>线格式（1.20.1）</b>：</p>
 * <pre>
 * VarInt count + count × [ ResourceLocation item | ResourceLocation variant | VarInt weight ]
 * </pre>
 * 条目上限 {@link #MAX_ENTRIES}，权重必须为正整数。
 */
public final class RiftSilverSyncS2CPacket {

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 10_000;

    private final List<RiftSilverSynced.Entry> entries;

    public RiftSilverSyncS2CPacket(List<RiftSilverSynced.Entry> entries) {
        this.entries = List.copyOf(entries == null ? List.of() : entries);
    }

    public List<RiftSilverSynced.Entry> entries() {
        return entries;
    }

    public static void encode(RiftSilverSyncS2CPacket packet, FriendlyByteBuf buf) {
        List<RiftSilverSynced.Entry> entries = packet.entries;
        if (entries.size() > MAX_ENTRIES) {
            throw new EncoderException("裂罅碎银同步包条目过多：" + entries.size() + "（上限 " + MAX_ENTRIES + "）");
        }
        buf.writeVarInt(entries.size());
        for (RiftSilverSynced.Entry entry : entries) {
            buf.writeResourceLocation(entry.item());
            buf.writeResourceLocation(entry.variant());
            buf.writeVarInt(entry.weight());
        }
    }

    public static RiftSilverSyncS2CPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new DecoderException("裂罅碎银同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
        }
        List<RiftSilverSynced.Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ResourceLocation item = buf.readResourceLocation();
            ResourceLocation variant = buf.readResourceLocation();
            int weight = buf.readVarInt();
            if (weight <= 0) {
                throw new DecoderException("裂罅碎银同步包权重非法：" + weight);
            }
            entries.add(new RiftSilverSynced.Entry(item, variant, weight));
        }
        return new RiftSilverSyncS2CPacket(entries);
    }

    public static void handle(RiftSilverSyncS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSink.apply(packet.entries)));
        context.setPacketHandled(true);
    }

    /** 客户端落点：独立内部类，保证专用服加载本包类时不去解析客户端专用引用。 */
    @OnlyIn(Dist.CLIENT)
    private static final class ClientSink {

        private ClientSink() {
        }

        private static void apply(List<RiftSilverSynced.Entry> entries) {
            RiftSilverSynced.apply(entries);
        }
    }
}
