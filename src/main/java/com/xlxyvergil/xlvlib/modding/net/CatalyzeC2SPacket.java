package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Objects;

/** Protocol 2. No context-free actions. Client → server: request capacity doubling on the current Teshin page. */
public record CatalyzeC2SPacket(TeshinActionContext context) implements CustomPacketPayload {

    /** 载荷类型 id：{@code xlvlib:modding_catalyze}。 */
    public static final CustomPacketPayload.Type<CatalyzeC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_catalyze"));

    /** 网络编解码：委托 {@link TeshinWire} 的上下文编解码。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, CatalyzeC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public CatalyzeC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return new CatalyzeC2SPacket(TeshinWire.read(buf, false));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, CatalyzeC2SPacket packet) {
                    TeshinWire.put(packet.context(), buf);
                }
            };

    public CatalyzeC2SPacket {
        Objects.requireNonNull(context);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * 服务端载荷处理器：在服务端主线程执行，只接受服务端玩家，随后交给权威事务
     * {@link ModdingServerHandler#paid} 重新校验上下文/状态/材料并回传终态结果。
     */
    public static void handle(CatalyzeC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ModdingServerHandler.paid(player, packet.context(), null, -1, 0);
            }
        });
    }
}
