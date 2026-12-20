package com.xlxyvergil.tcclib.net;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：按源下发通用普通物品变体的定义表（source + id → 原始 JSON 文本）。
 * 对应 {@code LibNet} 消息 id 2（新通用层；旧 {@code VariantSyncS2CPacket} 仍为 id 1 且不动）。
 *
 * <p><b>线格式（1.20.1）：</b></p>
 * <pre>
 * UTF(source, 64) + VarInt count + count × [ ResourceLocation id | UTF(MAX_JSON) json ]
 * </pre>
 *
 * <p>与旧包不同：<b>空表也照常发送</b>（服务端本源为空是合法状态，客户端据此清空本源）。
 * 上限与旧包一致：单条 {@link #MAX_JSON}、条目数 {@link #MAX_ENTRIES}、
 * 全包字符总量 {@link #MAX_TOTAL_JSON_CHARS}。</p>
 */
public final class ItemVariantSyncS2CPacket {

    /** 单条 JSON 上限：256 KB。 */
    public static final int MAX_JSON = 262_144;

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 10_000;

    /** 全包 JSON 字符总量上限。 */
    public static final long MAX_TOTAL_JSON_CHARS = 1_048_576L;

    /** 源目录标识（如 {@code weapon_mods}）。 */
    private final String source;

    /** id → 原始 JSON 文本；不可变。 */
    private final Map<ResourceLocation, String> rawById;

    public ItemVariantSyncS2CPacket(String source, Map<ResourceLocation, String> rawById) {
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("source 不能为空");
        }
        this.source = source;
        this.rawById = Collections.unmodifiableMap(new LinkedHashMap<>(rawById == null ? Map.of() : rawById));
    }

    public String source() {
        return source;
    }

    public Map<ResourceLocation, String> rawById() {
        return rawById;
    }

    public static void encode(ItemVariantSyncS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.source, 64);
        buf.writeVarInt(packet.rawById.size());
        for (Map.Entry<ResourceLocation, String> entry : packet.rawById.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            // 单条超限时 writeUtf 抛 EncoderException：数据问题应炸在发送侧而不是悄悄截断
            buf.writeUtf(entry.getValue(), MAX_JSON);
        }
    }

    public static ItemVariantSyncS2CPacket decode(FriendlyByteBuf buf) {
        String source = buf.readUtf(64);
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new DecoderException("通用物品变体同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
        }
        Map<ResourceLocation, String> raw = new LinkedHashMap<>(Math.min(count, 1024));
        long total = 0L;
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String json = buf.readUtf(MAX_JSON);
            total += json.length();
            if (total > MAX_TOTAL_JSON_CHARS) {
                throw new DecoderException("通用物品变体同步包内容超限：" + total + " 字符（上限 " + MAX_TOTAL_JSON_CHARS + "）");
            }
            if (raw.put(id, json) != null) {
                throw new DecoderException("通用物品变体同步包出现重复 id：" + id);
            }
        }
        return new ItemVariantSyncS2CPacket(source, raw);
    }

    public static void handle(ItemVariantSyncS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSink.apply(packet.source, packet.rawById)));
        context.setPacketHandled(true);
    }

    /**
     * 客户端落点：独立内部类，保证专用服加载本包类时不去解析客户端专用引用。
     */
    @OnlyIn(Dist.CLIENT)
    private static final class ClientSink {

        private ClientSink() {
        }

        private static void apply(String source, Map<ResourceLocation, String> rawById) {
            VariantSyncHandler.onItemSnapshotReceived(source, rawById);
        }
    }
}
