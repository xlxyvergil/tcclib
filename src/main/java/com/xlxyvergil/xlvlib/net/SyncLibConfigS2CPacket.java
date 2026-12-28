package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.config.LibConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;


/**
 * 服务端 → 客户端：整份 {@code xlvlib-common.toml} 全文。
 *
 *
 * <p><b>1.21.1 迁移</b>：旧版 Forge 的「单通道 + 上下文入队」整套换成
 * {@link CustomPacketPayload} + {@link StreamCodec}；{@code PayloadRegistrar} 默认就把处理器包在
 * 主线程执行（{@code HandlerThread.MAIN}），所以这里不再自己 enqueueWork 到主线程。
 * 按物理端分发的工具类也随 Forge 一起消失，客户端专属代码收在同包的 {@code ClientSink} 里——
 * 它在服务端永远不会被初始化，因此 {@code net.minecraft.client.*} 的引用不会在专用服务端爆炸。</p>
 */
public record SyncLibConfigS2CPacket(String toml) implements CustomPacketPayload {

    /** TOML 文本长度上限，防止异常数据导致解码越界。 */
    private static final int MAX_TOML_LENGTH = 262144;

    public static final CustomPacketPayload.Type<SyncLibConfigS2CPacket> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "sync_lib_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncLibConfigS2CPacket> STREAM_CODEC =
        new StreamCodec<>() {
            @Override
            public SyncLibConfigS2CPacket decode(RegistryFriendlyByteBuf buf) {
                return new SyncLibConfigS2CPacket(buf.readUtf(MAX_TOML_LENGTH));
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, SyncLibConfigS2CPacket packet) {
                buf.writeUtf(packet.toml(), MAX_TOML_LENGTH);
            }
        };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * 包处理入口，注册时挂成 {@code playToClient}，只有客户端会收到这个包。
     */
    public static void handle(SyncLibConfigS2CPacket packet, IPayloadContext context) {
        LibConfig.applySynced(packet.toml());
    }
}
