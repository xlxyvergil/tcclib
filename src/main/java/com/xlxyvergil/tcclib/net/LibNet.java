package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.minecraft.server.level.ServerPlayer;

/**
 * tcclib 自己的网络包注册。
 *
 * <p>本库刻意只做一件事：把服务端那份 {@code tcclib-common.toml} 整份发给连上来的客户端。
 * 变体定义<b>不走网络</b>——它是静态资源数据，两端各自从自己的 jar / 资源包读取
 * （客户端入口见 {@code TcclibClient#registerClientReloadListeners}）。</p>
 *
 * <p><b>1.21.1 迁移</b>：旧版 Forge 的「单通道 + 编号注册消息」模型
 * 整套没有了，改为监听 {@link RegisterPayloadHandlersEvent}（mod 总线事件），
 * 用 {@link PayloadRegistrar#playToClient} 声明方向。三个参数分别是 {@code Type}、{@code StreamCodec}
 * 与处理器方法引用，方向由调用的方法决定，不再有 {@code NetworkDirection}。
 * 发送侧也换成 {@link PacketDistributor}。</p>
 *
 * <p>协议版本仍然固定为 {@code "4"}：它现在作为 {@code registrar(version)} 的协议版本参与握手校验，
 * 改了包的字段就必须升版本，否则新旧两端会互相同意连接然后解析出乱码。
 * （{@code "1"} 是只同步 15 个数值的旧协议；{@code "2"} 是不含变体同步包的版本；
 * {@code "3"} 是含变体定义同步包的版本，该通道已随变体定义改为本地读取一并移除。）</p>
 */
public final class LibNet {

    /** 协议版本；包结构一变就升，两端不一致时在登录阶段直接被拒绝。 */
    public static final String PROTOCOL_VERSION = "4";

    private LibNet() {
    }

    /**
     * 注册本库的网络包。由 mod 总线上的 {@link RegisterPayloadHandlersEvent} 触发，早于任何发包。
     *
     * <p>不再需要自己的「是否已注册」幂等开关：事件只会触发一次，且重复注册同名 {@code Type}
     * 会被框架自己拒绝。</p>
     */
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(
            SyncLibConfigS2CPacket.TYPE,
            SyncLibConfigS2CPacket.STREAM_CODEC,
            SyncLibConfigS2CPacket::handle);
        Tcclib.LOGGER.debug("tcclib: 网络包已注册，协议版本 {}", PROTOCOL_VERSION);
    }

    /** 把配置全文发给单个玩家。 */
    public static void sendToPlayer(final ServerPlayer player, final SyncLibConfigS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }
}
