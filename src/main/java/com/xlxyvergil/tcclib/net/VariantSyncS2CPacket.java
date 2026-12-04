package com.xlxyvergil.tcclib.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端的变体定义同步包（一个命名空间的一个分片）。
 *
 * <p><b>为什么发 JSON 原文而不是解析后的字段</b>：变体定义可以是子类
 * （xlvb 的 {@code XlBoundVariantDefinition} 带 {@code tier}），若本库先解析成基类字段再发，
 * 客户端拿到的就是丢字段的基类。所以这里只搬运 {@code ResourceLocation → JSON 字符串}，
 * 客户端用同一个 {@code definitionFactory} 重建，私有字段与子类语义全程不丢。</p>
 *
 * <p><b>载荷布局</b>（固定顺序，改动必须同步升 {@link LibNet#PROTOCOL_VERSION}）：
 * <pre>
 * utf    namespace
 * bool   reset        首个分片为 true：客户端丢弃该命名空间的未完成分片后重新累积
 * varint chunkIndex   本分片序号（0 起）
 * varint chunkCount   分片总数（≥1）
 * varint entryCount   本分片的条目数（≤ {@link #MAX_ENTRIES_PER_PACKET}）
 * repeat entryCount:
 *     resourceLocation id
 *     utf(json)        ≤ {@link #MAX_JSON_LENGTH}
 * </pre>
 * 每个长度都带上限：畸形包在解码阶段就被拒绝，客户端不会因为一个伪造的计数去无限分配内存。</p>
 *
 * <p>解码校验失败一律抛 {@link IllegalArgumentException}，由网络层断开该连接——不静默吞掉，
 * 否则客户端会带着半份定义继续渲染，问题只是从「紫黑格」变成「部分紫黑格」，更难查。</p>
 */
public class VariantSyncS2CPacket {

    /** 命名空间 utf 上限（命名空间受 {@code [a-z0-9_.-]} 限制，64 足够）。 */
    public static final int MAX_NAMESPACE_LENGTH = 64;

    /** 单条 JSON 字符串上限（字符数）；挡住恶意超长串，也挡住异常数据把整包拖爆。 */
    public static final int MAX_JSON_LENGTH = 1024 * 1024;

    /** 单包条目数上限；真正的分片依据是体积预算，这个只是兜底。 */
    public static final int MAX_ENTRIES_PER_PACKET = 4096;

    private final String namespace;
    private final boolean reset;
    private final int chunkIndex;
    private final int chunkCount;
    private final Map<ResourceLocation, String> entries;

    public VariantSyncS2CPacket(String namespace,
                                boolean reset,
                                int chunkIndex,
                                int chunkCount,
                                Map<ResourceLocation, String> entries) {
        this.namespace = namespace == null ? "" : namespace;
        this.reset = reset;
        this.chunkIndex = chunkIndex;
        this.chunkCount = chunkCount;
        this.entries = entries == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    /** 本包所属命名空间。 */
    public String namespace() {
        return namespace;
    }

    /** 是否是某次同步的第一个分片。 */
    public boolean reset() {
        return reset;
    }

    /** 分片序号（0 起）。 */
    public int chunkIndex() {
        return chunkIndex;
    }

    /** 分片总数（≥1）。 */
    public int chunkCount() {
        return chunkCount;
    }

    /** 本分片的 {@code id → JSON 原文}（不可变）。 */
    public Map<ResourceLocation, String> entries() {
        return entries;
    }

    void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(namespace, MAX_NAMESPACE_LENGTH);
        buffer.writeBoolean(reset);
        buffer.writeVarInt(chunkIndex);
        buffer.writeVarInt(chunkCount);
        buffer.writeVarInt(entries.size());
        for (Map.Entry<ResourceLocation, String> entry : entries.entrySet()) {
            buffer.writeResourceLocation(entry.getKey());
            buffer.writeUtf(entry.getValue(), MAX_JSON_LENGTH);
        }
    }

    static VariantSyncS2CPacket decode(FriendlyByteBuf buffer) {
        // 顺序不能变：先读受上限保护的固定头，再读用来分配集合的计数字段
        String namespace = buffer.readUtf(MAX_NAMESPACE_LENGTH);
        if (namespace.isEmpty()) {
            throw new IllegalArgumentException("variant sync packet has an empty namespace");
        }
        boolean reset = buffer.readBoolean();
        int chunkIndex = buffer.readVarInt();
        int chunkCount = buffer.readVarInt();
        if (chunkCount <= 0 || chunkIndex < 0 || chunkIndex >= chunkCount) {
            throw new IllegalArgumentException("variant sync packet has invalid chunk " + chunkIndex + "/" + chunkCount);
        }
        int entryCount = buffer.readVarInt();
        if (entryCount < 0 || entryCount > MAX_ENTRIES_PER_PACKET) {
            throw new IllegalArgumentException("variant sync packet has invalid entry count " + entryCount);
        }
        Map<ResourceLocation, String> entries = new LinkedHashMap<>(Math.max(4, entryCount));
        for (int index = 0; index < entryCount; index++) {
            ResourceLocation id = buffer.readResourceLocation();
            String json = buffer.readUtf(MAX_JSON_LENGTH);
            entries.put(id, json);
        }
        return new VariantSyncS2CPacket(namespace, reset, chunkIndex, chunkCount, entries);
    }

    void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        // 网络线程只做搬运：解析与写覆盖层都切回客户端主线程，避免与渲染线程（模型谓词每帧读表）抢数据集
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.xlxyvergil.tcclib.client.VariantSyncClient.accept(
                        namespace, reset, chunkIndex, chunkCount, entries)));
        context.setPacketHandled(true);
    }

    @Override
    public String toString() {
        return "VariantSyncS2CPacket{" + namespace + ", chunk=" + chunkIndex + "/" + chunkCount
                + ", entries=" + entries.size() + "}";
    }
}
