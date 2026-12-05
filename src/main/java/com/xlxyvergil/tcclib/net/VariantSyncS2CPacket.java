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
 * 服务端 → 客户端：下发整张变体定义表（id → 原始 JSON 文本）。
 *
 * <p><b>为什么是原始文本：</b>内容模组的私有字段（如 xlvb 的 {@code tier}）只在原文里；
 * 客户端落表后仍要从 {@code VariantDatapackSource#rawJson} 读原文，所以传输层保持原样，
 * 不做 DTO 序列化。</p>
 *
 * <p><b>协议（1.20.1）：</b></p>
 * <pre>
 * VarInt count
 * count × [ ResourceLocation id | UTF(MAX_JSON) json ]
 * </pre>
 *
 * <p><b>为什么手动写 count 而不用 {@code writeMap}：</b>{@code readMap} 在分配容器前无法拒绝
 * 恶意 count；这里先读 count 并校验上限，再逐条读，避免超大包把客户端内存打爆。</p>
 *
 * <p>只跑在 {@code PLAY_TO_CLIENT} 方向；{@link #handle} 把落表丢回客户端主线程
 * （{@code enqueueWork}），并声明包已处理。</p>
 */
public final class VariantSyncS2CPacket {

    /** 单条 JSON 上限：256 KB，与 {@code SyncLibConfigS2CPacket.MAX_TOML_LENGTH} 同量级。 */
    public static final int MAX_JSON = 262_144;

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 10_000;

    /** 全包 JSON 字符总量上限（防御异常/恶意包；正常变体表远小于此值）。 */
    public static final long MAX_TOTAL_JSON_CHARS = 1_048_576L;

    /** id → 原始 JSON 文本；不可变。 */
    private final Map<ResourceLocation, String> rawById;

    public VariantSyncS2CPacket(Map<ResourceLocation, String> rawById) {
        this.rawById = Collections.unmodifiableMap(new LinkedHashMap<>(rawById));
    }

    public Map<ResourceLocation, String> rawById() {
        return rawById;
    }

    public int size() {
        return rawById.size();
    }

    public static void encode(VariantSyncS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.rawById.size());
        for (Map.Entry<ResourceLocation, String> entry : packet.rawById.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            // 单条超限时 writeUtf 抛 EncoderException：这是数据问题，应该炸在发送侧而不是悄悄截断
            buf.writeUtf(entry.getValue(), MAX_JSON);
        }
    }

    public static VariantSyncS2CPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new DecoderException("变体同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
        }
        Map<ResourceLocation, String> raw = new LinkedHashMap<>(Math.min(count, 1024));
        long total = 0L;
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String json = buf.readUtf(MAX_JSON);
            total += json.length();
            if (total > MAX_TOTAL_JSON_CHARS) {
                throw new DecoderException("变体同步包内容超限：" + total + " 字符（上限 " + MAX_TOTAL_JSON_CHARS + "）");
            }
            if (raw.put(id, json) != null) {
                throw new DecoderException("变体同步包出现重复 id：" + id);
            }
        }
        return new VariantSyncS2CPacket(raw);
    }

    public static void handle(VariantSyncS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        // 解析 + 落表会在客户端主线程执行（会整体替换 ItemProperties 逐帧读取的表）
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSink.apply(packet.rawById)));
        context.setPacketHandled(true);
    }

    /**
     * 客户端落点：独立内部类，保证专用服加载本包类时不去解析客户端专用引用。
     */
    @OnlyIn(Dist.CLIENT)
    private static final class ClientSink {

        private ClientSink() {
        }

        private static void apply(Map<ResourceLocation, String> rawById) {
            VariantSyncHandler.onSnapshotReceived(rawById);
        }
    }
}
