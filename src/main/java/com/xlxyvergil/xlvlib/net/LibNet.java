package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * xlvlib 自己的网络通道。
 *
 * <p>本库做四件事：把服务端那份 {@code xlvlib-common.toml} 整份发给连上来的客户端；
 * 在数据包同步完成时把服务端的整张变体定义表（id → 原始 JSON 文本）下发给玩家；
 * 同一时机把服务端当前生效的爆头/弱点规则表（实体 id → 规范 JSON 文本）发给客户端，
 * 该快照只用于客户端 F3+B 调试叠加层，不参与服务端判定。
 * 同一时机把服务端当前有效的裂罅碎银条目发给客户端，供 JEI 显示产物与概率。
 * 仍然没有 dispatch 抽象层、没有包注册表——包多到需要那套东西的时候再抽。</p>
 *
 * <p>协议版本固定为 {@code "10"}，且作为登录期的双向校验条件：改了包的字段就必须升版本，
 * 否则新旧两端会互相同意连接然后解析出乱码。
 * （{@code "1"} 是只同步 15 个数值的旧协议；{@code "2"} 是不含变体同步包的版本；
 * {@code "3"} 是含变体定义同步包的版本；{@code "4"} 是移除该通道、变体改为两端各读自己 jar
 * 的版本，该版本下客户端读不到 {@code data/} 内容；
 * {@code "5"} 恢复服务端下发变体定义，并以 {@code registerClientHooks()} 的登出清表取代客户端资源重载；
 * {@code "6"} 新增按源通用变体同步包，即消息 id 2 的 {@code ItemVariantSyncS2CPacket}；
 * {@code "7"} 为 0.3.0 通用变体与商店载荷版本；{@code "8"} 新增数据包槽组定义同步包；
 * {@code "9"} 新增爆头/弱点规则同步包 {@code HeadshotRuleSyncS2CPacket}，仅用于客户端调试叠加层；
 * {@code "10"} 新增裂罅碎银条目同步包 {@code RiftSilverSyncS2CPacket}，供客户端 JEI 显示产物与概率。）</p>
 */
public final class LibNet {

    /** 协议版本；包结构一变就升，两端不一致时 Forge 会在登录阶段直接拒绝连接。 */
    public static final String PROTOCOL_VERSION = "10";

    /** 通道路径；完整通道名是 {@code xlvlib:main}。 */
    private static final String CHANNEL_PATH = "main";

    /** 本库唯一的通道。 */
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        Xlvlib.id(CHANNEL_PATH),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals);

    /** 下一个可用的消息 id；配置同步占用 0，通用物品变体同步占用 1，槽组定义同步占用 2，爆头规则同步占用 3，裂罅碎银同步占用 4。 */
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
        // 消息 id 1：通用物品变体按源同步
        CHANNEL.registerMessage(
            nextMessageId++,
            ItemVariantSyncS2CPacket.class,
            ItemVariantSyncS2CPacket::encode,
            ItemVariantSyncS2CPacket::decode,
            ItemVariantSyncS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 消息 id 3：数据包武器改装槽组定义同步
        CHANNEL.registerMessage(
            nextMessageId++,
            WeaponModSlotSyncS2CPacket.class,
            WeaponModSlotSyncS2CPacket::encode,
            WeaponModSlotSyncS2CPacket::decode,
            WeaponModSlotSyncS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 爆头/弱点规则表同步（仅客户端 F3+B 调试叠加层读取）
        CHANNEL.registerMessage(
            nextMessageId++,
            HeadshotRuleSyncS2CPacket.class,
            HeadshotRuleSyncS2CPacket::encode,
            HeadshotRuleSyncS2CPacket::decode,
            HeadshotRuleSyncS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 裂罅碎银有效条目同步（供客户端 JEI 显示产物与概率）
        CHANNEL.registerMessage(
            nextMessageId++,
            RiftSilverSyncS2CPacket.class,
            RiftSilverSyncS2CPacket::encode,
            RiftSilverSyncS2CPacket::decode,
            RiftSilverSyncS2CPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        Xlvlib.LOGGER.debug("xlvlib: 网络通道 xlvlib:{} 已注册，协议版本 {}", CHANNEL_PATH, PROTOCOL_VERSION);
    }
}
