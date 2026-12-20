package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端 → 客户端：按源下发通用普通物品变体的定义表（source + id → 原始 JSON 文本）。
 * 对应 0.2.0 新通用层的按源同步包（旧 {@code SyncVariantDefinitionsS2CPacket} 仍为旧层且不动）。
 *
 * <p><b>1.21.1 线格式</b>（{@link RegistryFriendlyByteBuf}）：</p>
 * <pre>
 * UTF(source, 64) + VarInt count + count × [ ResourceLocation id | UTF(MAX_JSON) json ]
 * </pre>
 *
 * <p>与旧包不同：<b>空表也照常发送</b>（服务端本源为空是合法状态，客户端据此清空本源）。
 * 上限与旧包一致：单条 {@link #MAX_JSON}、条目数 {@link #MAX_ENTRIES}、
 * 全包字符总量 {@link #MAX_TOTAL_JSON_CHARS}。</p>
 *
 * <p>本类会被专用服加载，因此除 {@link ClientSink} 的落表入口外不允许出现任何
 * {@code net.minecraft.client.*} 引用；落表逻辑在 {@link VariantSyncHandler} 与
 * {@code ItemVariantDatapackSource} 里，与侧无关。</p>
 */
public final class ItemVariantSyncS2CPacket implements CustomPacketPayload {

    /** 单条 JSON 上限：256 KB。 */
    public static final int MAX_JSON = 262_144;

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 10_000;

    /** 全包 JSON 字符总量上限。 */
    public static final long MAX_TOTAL_JSON_CHARS = 1_048_576L;

    public static final Type<ItemVariantSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "sync_item_variants"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ItemVariantSyncS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ItemVariantSyncS2CPacket decode(final RegistryFriendlyByteBuf buffer) {
                    final String source = buffer.readUtf(64);
                    final int count = buffer.readVarInt();
                    if (count < 0 || count > MAX_ENTRIES) {
                        throw new DecoderException("通用物品变体同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
                    }
                    final Map<ResourceLocation, String> raw = new LinkedHashMap<>(Math.min(Math.max(4, count), 1024));
                    long total = 0L;
                    for (int i = 0; i < count; i++) {
                        final ResourceLocation id = buffer.readResourceLocation();
                        final String json = buffer.readUtf(MAX_JSON);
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

                @Override
                public void encode(final RegistryFriendlyByteBuf buffer, final ItemVariantSyncS2CPacket packet) {
                    buffer.writeUtf(packet.source(), 64);
                    buffer.writeVarInt(packet.rawById().size());
                    for (Map.Entry<ResourceLocation, String> entry : packet.rawById().entrySet()) {
                        buffer.writeResourceLocation(entry.getKey());
                        // 单条超限时 writeUtf 抛 EncoderException：数据问题应炸在发送侧而不是悄悄截断
                        buffer.writeUtf(entry.getValue(), MAX_JSON);
                    }
                }
            };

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
        return this.source;
    }

    public Map<ResourceLocation, String> rawById() {
        return this.rawById;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 客户端处理入口：只做落表，不触碰任何客户端专属类型。 */
    public static void handle(final ItemVariantSyncS2CPacket packet, final IPayloadContext context) {
        ClientSink.accept(packet.source(), packet.rawById());
    }

    /**
     * 客户端落表隔离层：收到的按源快照交给 {@link VariantSyncHandler#onItemSnapshotReceived}。
     * 执行线程为 {@code HandlerThread.MAIN}（{@code PayloadRegistrar.playToClient} 默认），无需额外 enqueueWork。
     */
    private static final class ClientSink {

        private ClientSink() {
        }

        private static void accept(final String source, final Map<ResourceLocation, String> rawById) {
            VariantSyncHandler.onItemSnapshotReceived(source, rawById);
        }
    }
}
