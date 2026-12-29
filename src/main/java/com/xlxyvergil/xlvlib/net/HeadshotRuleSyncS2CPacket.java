package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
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
 * 服务端 → 客户端：下发服务端当前生效的爆头/弱点规则表（实体注册 id → 规范 JSON 文本）。
 *
 * <p>这份快照只供客户端 F3+B 调试叠加层读取。爆头/弱点的实际判定始终在服务端用服务端本地规则表完成，
 * 本载荷不会改变任何判定逻辑；客户端收到后的严格校验与原子落表见
 * {@link HeadshotRules#applySyncedRules(Map)}。</p>
 *
 * <p><b>线格式（1.21.1，{@link RegistryFriendlyByteBuf}）：</b></p>
 * <pre>
 * VarInt count + count × [ ResourceLocation entityId | UTF(entryJson, MAX_JSON) ]
 * </pre>
 *
 * <p><b>空表照常发送</b>：服务端确实没有任何规则是合法状态，客户端据此保存一张空快照，而不是回退到本地规则。
 * 上限：单条 {@link #MAX_JSON} 字符、条目数 {@link #MAX_ENTRIES}、全包字符总量 {@link #MAX_TOTAL_JSON_CHARS}；
 * 解码遇到条目数越界、重复实体 id 或总量超限时抛出 {@link DecoderException} 整包拒绝。</p>
 *
 * <p>本类会被专用服加载，因此不引用任何客户端专用类型；落表入口 {@link HeadshotRules#applySyncedRules(Map)}
 * 是公共类里的线程安全静态方法，处理线程为 {@code HandlerThread.MAIN}（{@code PayloadRegistrar.playToClient} 默认）。</p>
 */
public final class HeadshotRuleSyncS2CPacket implements CustomPacketPayload {

    /** 单条规则 JSON 上限：32768 字符。 */
    public static final int MAX_JSON = 32_768;

    /** 条目数上限（防御异常/恶意包）。 */
    public static final int MAX_ENTRIES = 4096;

    /** 全包 JSON 字符总量上限。 */
    public static final long MAX_TOTAL_JSON_CHARS = 1_048_576L;

    public static final Type<HeadshotRuleSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "sync_headshot_rules"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HeadshotRuleSyncS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public HeadshotRuleSyncS2CPacket decode(final RegistryFriendlyByteBuf buffer) {
                    final int count = buffer.readVarInt();
                    if (count < 0 || count > MAX_ENTRIES) {
                        throw new DecoderException("爆头规则同步包条目数非法：" + count + "（上限 " + MAX_ENTRIES + "）");
                    }
                    final Map<ResourceLocation, String> raw = new LinkedHashMap<>(Math.min(Math.max(4, count), 1024));
                    long total = 0L;
                    for (int i = 0; i < count; i++) {
                        final ResourceLocation id = buffer.readResourceLocation();
                        final String json = buffer.readUtf(MAX_JSON);
                        total += json.length();
                        if (total > MAX_TOTAL_JSON_CHARS) {
                            throw new DecoderException("爆头规则同步包内容超限：" + total + " 字符（上限 " + MAX_TOTAL_JSON_CHARS + "）");
                        }
                        if (raw.put(id, json) != null) {
                            throw new DecoderException("爆头规则同步包出现重复实体 id：" + id);
                        }
                    }
                    return new HeadshotRuleSyncS2CPacket(raw);
                }

                @Override
                public void encode(final RegistryFriendlyByteBuf buffer, final HeadshotRuleSyncS2CPacket packet) {
                    buffer.writeVarInt(packet.rawById().size());
                    for (Map.Entry<ResourceLocation, String> entry : packet.rawById().entrySet()) {
                        buffer.writeResourceLocation(entry.getKey());
                        // 单条超限时 writeUtf 抛 EncoderException：数据问题应在发送侧暴露而不是悄悄截断
                        buffer.writeUtf(entry.getValue(), MAX_JSON);
                    }
                }
            };

    /** 实体注册 id → 规范 JSON 文本；不可变。 */
    private final Map<ResourceLocation, String> rawById;

    public HeadshotRuleSyncS2CPacket(Map<ResourceLocation, String> rawById) {
        this.rawById = Collections.unmodifiableMap(new LinkedHashMap<>(rawById == null ? Map.of() : rawById));
    }

    public Map<ResourceLocation, String> rawById() {
        return this.rawById;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 客户端处理入口：只更新调试用快照，不触碰服务端判定表，也不引用客户端专属类型。 */
    public static void handle(final HeadshotRuleSyncS2CPacket packet, final IPayloadContext context) {
        HeadshotRules.applySyncedRules(packet.rawById());
    }
}
