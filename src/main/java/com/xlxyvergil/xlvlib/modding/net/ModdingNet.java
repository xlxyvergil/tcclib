package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 改装网络协议 {@code xlvlib:modding} v2（协议版本 {@code "2"}）：催化、极性、结果、选页、上下文、交换。
 *
 * <p><b>1.21.1 NeoForge 网络模型</b>：由 mod 总线事件 {@link RegisterPayloadHandlersEvent} 注册；
 * 按方向登记六个 {@link net.minecraft.network.protocol.common.custom.CustomPacketPayload}：</p>
 * <ul>
 *   <li>{@link CatalyzeC2SPacket}（C→S，{@code xlvlib:modding_catalyze}）</li>
 *   <li>{@link SetPolarityC2SPacket}（C→S，{@code xlvlib:modding_set_polarity}）</li>
 *   <li>{@link TeshinActionContext.Select}（C→S，{@code xlvlib:modding_select}）</li>
 *   <li>{@link TeshinActionContext.Exchange}（C→S，{@code xlvlib:modding_exchange}）</li>
 *   <li>{@link ModdingResultS2CPacket}（S→C，{@code xlvlib:modding_result}）</li>
 *   <li>{@link TeshinWire.Ack}（S→C，{@code xlvlib:modding_ack}）</li>
 * </ul>
 */
public final class ModdingNet {

    /** {@code xlvlib:modding} 的协议版本（协议 2：全部动作携带 TeshinActionContext）。 */
    public static final String PROTOCOL_VERSION = "2";

    /** 协议语义标识：{@code xlvlib:modding}（NeoForge 1.21.1 不使用旧式 channel 注册）。 */
    public static final ResourceLocation CHANNEL_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding");

    private ModdingNet() {
    }

    /** 在 mod 总线注册六个载荷。由主类监听 {@link RegisterPayloadHandlersEvent} 调用，早于任何收发。 */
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
        registrar.playToServer(
                TeshinActionContext.Select.TYPE,
                TeshinActionContext.Select.STREAM_CODEC,
                TeshinWire::handleSelect);
        registrar.playToServer(
                TeshinActionContext.Exchange.TYPE,
                TeshinActionContext.Exchange.STREAM_CODEC,
                TeshinWire::handleExchange);
        registrar.playToClient(
                ModdingResultS2CPacket.TYPE,
                ModdingResultS2CPacket.STREAM_CODEC,
                ModdingResultS2CPacket::handle);
        registrar.playToClient(
                TeshinWire.Ack.TYPE,
                TeshinWire.Ack.STREAM_CODEC,
                TeshinWire::handleAck);
    }

    /** 客户端 → 服务端：请求切换当前泰辛页面（只带意图与上下文）。 */
    public static void select(TeshinActionContext.Select packet) {
        PacketDistributor.sendToServer(packet);
    }

    /** 客户端 → 服务端：请求交换一个槽位（只带意图与上下文）。 */
    public static void exchange(TeshinActionContext.Exchange packet) {
        PacketDistributor.sendToServer(packet);
    }

    /** 客户端 → 服务端：请求对当前页面宿主执行催化（只带意图与上下文）。 */
    public static void sendCatalyze(TeshinActionContext context) {
        PacketDistributor.sendToServer(new CatalyzeC2SPacket(context));
    }

    /** 客户端 → 服务端：请求把当前页面宿主的某个槽位设置为指定有效极性（只带意图与上下文）。 */
    public static void sendSetPolarity(TeshinActionContext context, ResourceLocation group, int index,
                                       int polarityId) {
        PacketDistributor.sendToServer(new SetPolarityC2SPacket(context, group, index, polarityId));
    }

    /** 服务端 → 客户端：菜单时钟同步（由 {@code TeshinShopMenu#ack} 等调用）。 */
    public static void sync(ServerPlayer player, TeshinWire.Ack ack) {
        if (player == null || ack == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, ack);
    }

    /** 服务端 → 客户端：回传一次请求的终态结果（由 {@code ModdingServerHandler} 调用）。 */
    static void sendResult(ServerPlayer player, TeshinActionContext context, int action,
                           ModdingResultS2CPacket.Status status) {
        if (player == null || context == null || status == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new ModdingResultS2CPacket(context, action, status.ordinal()));
    }
}
