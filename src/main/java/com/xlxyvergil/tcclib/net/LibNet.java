package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * tcclib 自己的网络通道。
 *
 * <p>本库刻意只做一件事：把服务端那份 {@code tcclib-common.toml} 整份发给连上来的客户端。
 * 变体定义<b>不走网络</b>——它是静态资源数据，两端各自从自己的 jar / 资源包读取
 * （客户端入口见 {@code TcclibClient#registerClientReloadListeners}）。
 * 仍然没有 dispatch 抽象层、没有包注册表——包多到需要那套东西的时候再抽。</p>
 *
 * <p>协议版本固定为 {@code "4"}，且作为登录期的双向校验条件：改了包的字段就必须升版本，
 * 否则新旧两端会互相同意连接然后解析出乱码。
 * （{@code "1"} 是只同步 15 个数值的旧协议；{@code "2"} 是不含变体同步包的版本；
 * {@code "3"} 是含变体定义同步包的版本，该通道已随变体定义改为本地读取一并移除。）</p>
 */
public final class LibNet {

    /** 协议版本；包结构一变就升，两端不一致时 Forge 会在登录阶段直接拒绝连接。 */
    public static final String PROTOCOL_VERSION = "4";

    /** 通道路径；完整通道名是 {@code tcclib:main}。 */
    private static final String CHANNEL_PATH = "main";

    /** 本库唯一的通道。 */
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        Tcclib.id(CHANNEL_PATH),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals);

    /** 下一个可用的消息 id；配置同步占用 0（本通道唯一的包）。 */
    private static int nextMessageId;

    /** 是否已经注册过（防止 {@link #init()} 被调用多次时重复注册同一个消息 id）。 */
    private static boolean initialized;

    private LibNet() {
    }

    /**
     * 注册本库的网络包。必须在 mod 构造器里调用一次，早于任何发包。
     *
     * <p>幂等：重复调用只会在第二次开始直接返回，不会抛「消息 id 重复注册」。</p>
     */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        CHANNEL.registerMessage(
            nextMessageId++,
            SyncLibConfigS2CPacket.class,
            SyncLibConfigS2CPacket::encode,
            SyncLibConfigS2CPacket::decode,
            SyncLibConfigS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        Tcclib.LOGGER.debug("tcclib: 网络通道 tcclib:{} 已注册，协议版本 {}", CHANNEL_PATH, PROTOCOL_VERSION);
    }
}
