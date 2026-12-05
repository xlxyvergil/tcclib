package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端 → 客户端：整张变体定义表的原始 JSON 快照（id → 原始文本）。
 *
 * <p>1.21.1 客户端不复用服务端的数据包资源栈，{@code SimpleJsonResourceReloadListener} 在客户端只能
 * 读到原版资源包，读不到服务端/数据包里的 {@code curio_variants}。因此改由服务端在
 * {@code OnDatapackSyncEvent} 时把已装载的定义原样下发，客户端在
 * {@link VariantDatapackSource#applySnapshot(Map, String)} 里落表（见 PLAN §2.5/§5）。</p>
 *
 * <p>本类会被专用服加载，因此除了 {@link ClientSink} 之外不允许出现任何 {@code net.minecraft.client.*}
 * 引用；落表逻辑本身与侧无关，放在 {@link VariantDatapackSource} 里。</p>
 */
public record SyncVariantDefinitionsS2CPacket(Map<ResourceLocation, String> rawById) implements CustomPacketPayload {

    /** 单包最多携带的定义条数（decode 侧上限校验）。 */
    public static final int MAX_ENTRIES = 10000;
    /** 单条定义原始 JSON 的字符上限（与 SyncLibConfigS2CPacket 的 256 KiB 一致）。 */
    public static final int MAX_JSON_LENGTH = 262144;
    /** 整包原始 JSON 的总字符上限。 */
    public static final int MAX_TOTAL_JSON_LENGTH = 1048576;

    public static final Type<SyncVariantDefinitionsS2CPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "sync_variant_definitions"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncVariantDefinitionsS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SyncVariantDefinitionsS2CPacket decode(final RegistryFriendlyByteBuf buffer) {
                    final int count = buffer.readVarInt();
                    if (count < 0 || count > MAX_ENTRIES) {
                        throw new DecoderException("Invalid variant definition sync entry count: " + count);
                    }
                    final Map<ResourceLocation, String> rawById = new LinkedHashMap<>(Math.max(4, count));
                    int totalLength = 0;
                    for (int i = 0; i < count; i++) {
                        final ResourceLocation id = buffer.readResourceLocation();
                        final String json = buffer.readUtf(MAX_JSON_LENGTH);
                        if (rawById.put(id, json) != null) {
                            throw new DecoderException("Duplicate variant definition id in sync packet: " + id);
                        }
                        totalLength += json.length();
                        if (totalLength > MAX_TOTAL_JSON_LENGTH) {
                            throw new DecoderException("Variant definition sync packet too large: " + totalLength + " chars");
                        }
                    }
                    if (buffer.isReadable()) {
                        throw new DecoderException("Trailing bytes in variant definition sync packet: " + buffer.readableBytes());
                    }
                    return new SyncVariantDefinitionsS2CPacket(rawById);
                }

                @Override
                public void encode(final RegistryFriendlyByteBuf buffer, final SyncVariantDefinitionsS2CPacket packet) {
                    final Map<ResourceLocation, String> rawById = packet.rawById();
                    buffer.writeVarInt(rawById.size());
                    for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
                        buffer.writeResourceLocation(entry.getKey());
                        buffer.writeUtf(entry.getValue(), MAX_JSON_LENGTH);
                    }
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 客户端处理入口：只做落表，不触碰任何客户端专属类型。 */
    public static void handle(final SyncVariantDefinitionsS2CPacket packet, final IPayloadContext context) {
        ClientSink.accept(packet.rawById());
    }

    /**
     * 客户端落表隔离层。
     *
     * <p>按 {@code SyncLibConfigS2CPacket.ClientSink} 的范式把"处理"收进内部类；本包只做数据搬运，
     * 真正的落表在 {@link VariantDatapackSource} 内完成，因此这里也不需要 {@code net.minecraft.client.*}。
     * 执行线程：{@code PayloadRegistrar} 默认 {@code HandlerThread.MAIN}（见 1.21.1 NeoForge
     * {@code PayloadRegistrar.playToClient}），与 {@code SyncLibConfigS2CPacket} 一样不再额外 enqueueWork。</p>
     */
    private static final class ClientSink {
        private ClientSink() {
        }

        static void accept(final Map<ResourceLocation, String> rawById) {
            if (rawById == null || rawById.isEmpty()) {
                Tcclib.LOGGER.warn("tcclib: 收到空变体同步包，已忽略（不覆盖已有定义表）");
                return;
            }
            final int applied = VariantDatapackSource.INSTANCE.applySnapshot(rawById, "network");
            Tcclib.LOGGER.debug("tcclib: 已接收服务端变体定义 {} 条（有效 {} 条）", rawById.size(), applied);
        }
    }
}
