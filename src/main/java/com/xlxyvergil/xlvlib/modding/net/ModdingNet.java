package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * XLCC 独立的改装网络协议 {@code xlcc:modding} v1（协议版本 {@code "1"}）。
 *
 * <p>与 XLVLib 的 {@code xlvlib:main}（变体原始 JSON / 槽组同步，协议 8）完全独立：不改它的版本、载荷表或字段。
 * 本协议所有包都由 XLCC 自己的服务端/客户端处理器消费；服务端权威，客户端只发意图。</p>
 *
 * <p><b>1.21.1 NeoForge 网络模型</b>：旧版 Forge 的「单通道 + 编号注册消息」整套不存在，改由 mod 总线事件
 * {@link RegisterPayloadHandlersEvent} 注册。{@code Xlcc} 构造器调用
 * {@code modEventBus.addListener(ModdingNet::register)}；{@link #register} 用 {@code event.registrar("1")}
 * 声明协议版本，再按方向登记三个 {@link net.minecraft.network.protocol.common.custom.CustomPacketPayload}：</p>
 * <ul>
 *   <li>{@link CatalyzeC2SPacket}（C→S，{@code xlcc:modding_catalyze}）</li>
 *   <li>{@link SetPolarityC2SPacket}（C→S，{@code xlcc:modding_set_polarity}）</li>
 *   <li>{@link ModdingResultS2CPacket}（S→C，{@code xlcc:modding_result}）</li>
 * </ul>
 * {@link #CHANNEL_ID} 仅作为协议 {@code xlcc:modding} 的语义标识保留；1.21.1 的方向与类型由各载荷自身的
 * {@code TYPE} 与注册方向表达，不承诺与 1.20.1 旧通道跨版本互通。
 */
public final class ModdingNet {

    /** {@code xlcc:modding} 的协议版本。 */
    public static final String PROTOCOL_VERSION = "1";

    /** 协议语义标识：{@code xlcc:modding}（NeoForge 1.21.1 不使用旧式 channel 注册）。 */
    public static final ResourceLocation CHANNEL_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding");

    private ModdingNet() {
    }

    /**
     * 在 mod 总线注册三个载荷（方向 C2S / C2S / S2C）。由 {@code Xlcc} 构造器通过
     * {@code modEventBus.addListener(ModdingNet::register)} 触发，早于任何收发；不触碰 XLVLib 的载荷。
     */
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(
                CatalyzeC2SPacket.TYPE,
                CatalyzeC2SPacket.STREAM_CODEC,
                CatalyzeC2SPacket::handle);
        registrar.playToServer(
                SetPolarityC2SPacket.TYPE,
                SetPolarityC2SPacket.STREAM_CODEC,
                SetPolarityC2SPacket::handle);
        registrar.playToClient(
                ModdingResultS2CPacket.TYPE,
                ModdingResultS2CPacket.STREAM_CODEC,
                ModdingResultS2CPacket::handle);
    }

    /** 客户端 → 服务端：请求对当前打开的泰辛商店武器执行催化（只带意图，不带材料/价格/NBT）。 */
    public static void sendCatalyze(int requestId, int containerId) {
        PacketDistributor.sendToServer(new CatalyzeC2SPacket(requestId, containerId));
    }

    /** 客户端 → 服务端：请求把当前打开菜单里武器的某个槽位设置为指定有效极性（只带意图）。 */
    public static void sendSetPolarity(int requestId, int containerId, ResourceLocation group, int index,
                                       int polarityId) {
        PacketDistributor.sendToServer(new SetPolarityC2SPacket(requestId, containerId, group, index, polarityId));
    }

    /** 服务端 → 客户端：回传一次请求的终态结果（由 {@code ModdingServerHandler} 调用）。 */
    public static void sendResult(ServerPlayer player, int requestId, int action, int containerId,
                                  ModdingResultS2CPacket.Status status) {
        if (player == null || status == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player,
                new ModdingResultS2CPacket(requestId, action, containerId, status.ordinal()));
    }
}
