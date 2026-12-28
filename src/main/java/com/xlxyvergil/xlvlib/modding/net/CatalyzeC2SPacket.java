package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：请求催化当前泰辛商店菜单里的武器（{@code xlcc:modding_catalyze}）。
 *
 * <p>只表达意图：{@code requestId}（≥0）用于匹配结果提示，{@code containerId} 用于核对玩家当前打开的菜单。
 * 不携带任何武器、等级、成本、材料数量或 NBT；服务端一律重查。字段约束在规范构造器与 decode 侧各校验一次
 * （VarInt；负数直接拒包，不进入处理器）。</p>
 *
 * <p>1.21.1 NeoForge 载荷：实现 {@link CustomPacketPayload}，由 {@link ModdingNet#register} 在 mod 总线上
 * 以 {@code playToServer} 注册；业务处理在服务端主线程的 {@code enqueueWork} 内执行。</p>
 *
 * @param requestId   客户端生成的请求序号（VarInt，≥0）
 * @param containerId 客户端认为当前打开的菜单 id（VarInt，≥0）；与服务端不一致即拒绝
 */
public record CatalyzeC2SPacket(int requestId, int containerId) implements CustomPacketPayload {

    /** 载荷类型 id：{@code xlcc:modding_catalyze}。 */
    public static final CustomPacketPayload.Type<CatalyzeC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_catalyze"));

    /** 网络编解码：委托本类的 {@link #encode}/{@link #decode}，字段与校验语义与旧通道一致。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, CatalyzeC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public CatalyzeC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return CatalyzeC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, CatalyzeC2SPacket packet) {
                    packet.encode(buf);
                }
            };

    public CatalyzeC2SPacket {
        if (requestId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative requestId " + requestId);
        }
        if (containerId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative containerId " + containerId);
        }
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.requestId);
        buf.writeVarInt(this.containerId);
    }

    public static CatalyzeC2SPacket decode(RegistryFriendlyByteBuf buf) {
        int requestId = buf.readVarInt();
        int containerId = buf.readVarInt();
        if (requestId < 0 || containerId < 0) {
            throw new IllegalArgumentException("catalyze packet has negative field: requestId=" + requestId
                    + ", containerId=" + containerId);
        }
        return new CatalyzeC2SPacket(requestId, containerId);
    }

    /**
     * 服务端载荷处理器：在服务端主线程执行，只接受服务端玩家，随后交给权威事务
     * {@link ModdingServerHandler#handleCatalyze} 重新校验上下文/状态/材料并回传终态结果。
     */
    public static void handle(CatalyzeC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ModdingServerHandler.handleCatalyze(player, packet.requestId(), packet.containerId());
            }
        });
    }
}
