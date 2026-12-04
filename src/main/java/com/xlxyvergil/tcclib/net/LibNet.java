package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * tcclib 自己的网络通道。
 *
 * <p>本库刻意只做一件事：把服务端那份 {@code tcclib-common.toml} 整份发给连上来的客户端；
 * 另有一条同通道的变体定义同步包 {@link VariantSyncS2CPacket}（谁的数据谁发，见 {@link VariantSync}）。
 * 仍然没有 dispatch 抽象层、没有包注册表——包多到需要那套东西的时候再抽。</p>
 *
 * <p>协议版本固定为 {@code "3"}，且作为登录期的双向校验条件：改了包的字段就必须升版本，
 * 否则新旧两端会互相同意连接然后解析出乱码。
 * （{@code "1"} 是只同步 15 个数值的旧协议；{@code "2"} 是不含变体同步包的版本；
 * 两者载荷结构都不同，不能与新版互通。）</p>
 */
public final class LibNet {

    /** 协议版本；包结构一变就升，两端不一致时 Forge 会在登录阶段直接拒绝连接。 */
    public static final String PROTOCOL_VERSION = "3";

    /** 通道路径；完整通道名是 {@code tcclib:main}。 */
    private static final String CHANNEL_PATH = "main";

    /** 本库唯一的通道。 */
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        Tcclib.id(CHANNEL_PATH),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals);

    /** 下一个可用的消息 id；配置同步占用 0，变体同步占用 1。 */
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
        // 变体定义同步：内容模组自己决定何时发、发哪个命名空间，本库只提供通道与包
        CHANNEL.registerMessage(
            nextMessageId++,
            VariantSyncS2CPacket.class,
            VariantSyncS2CPacket::encode,
            VariantSyncS2CPacket::decode,
            VariantSyncS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        Tcclib.LOGGER.debug("tcclib: 网络通道 tcclib:{} 已注册，协议版本 {}", CHANNEL_PATH, PROTOCOL_VERSION);
    }
}
