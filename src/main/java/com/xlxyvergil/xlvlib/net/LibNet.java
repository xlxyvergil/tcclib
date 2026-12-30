package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.workbench.net.WorkbenchNet;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * xlvlib 自己的网络包注册。
 *
 * <p>五件事：把服务端那份 {@code xlvlib-common.toml} 整份发给连上来的客户端；
 * 把服务端装载好的通用物品变体定义表（id → 原始 JSON）下发给客户端
 * （{@link ItemVariantSyncS2CPacket}）；把服务端当前生效的爆头/弱点规则表发给客户端
 * （{@link HeadshotRuleSyncS2CPacket}，仅用于客户端 F3+B 调试叠加层，不参与服务端判定）；
 * 把服务端当前有效的裂罅碎银条目发给客户端（{@link RiftSilverSyncS2CPacket}，供 JEI 显示产物与概率）；
 * 注册工作台商店的 5 个载荷（{@link WorkbenchNet}）。</p>
 *
 * <p><b>1.21.1 迁移</b>：旧版 Forge 的「单通道 + 编号注册消息」模型整套没有了，改为监听
 * {@link RegisterPayloadHandlersEvent}（mod 总线事件），用 {@link PayloadRegistrar#playToClient}
 * / {@link PayloadRegistrar#playToServer} 声明方向。发送侧用 {@link PacketDistributor}。</p>
 *
 * <p>协议版本固定为 {@code "10"}：{@code "1"}~{@code "6"} 为旧版本；{@code "7"} = 0.3.0，
 * 通用物品变体同步 + 工作台商店载荷并入同一注册器；{@code "8"} 新增数据包槽组定义同步；
 * {@code "9"} 新增爆头/弱点规则同步载荷，仅用于客户端调试叠加层；{@code "10"} 新增裂罅碎银条目同步载荷。</p>
 */
public final class LibNet {

    /** 协议版本；包结构一变就升，两端不一致时在登录阶段直接被拒绝。 */
    public static final String PROTOCOL_VERSION = "10";

    private LibNet() {
    }

    /** 注册本库的网络包。由 mod 总线上的 {@link RegisterPayloadHandlersEvent} 触发，早于任何发包。 */
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(
            SyncLibConfigS2CPacket.TYPE,
            SyncLibConfigS2CPacket.STREAM_CODEC,
            SyncLibConfigS2CPacket::handle);
        // 0.2.0+ 通用层：按源下发普通物品变体定义（空表也发送）
        registrar.playToClient(
            ItemVariantSyncS2CPacket.TYPE,
            ItemVariantSyncS2CPacket.STREAM_CODEC,
            ItemVariantSyncS2CPacket::handle);
        // 数据包武器改装槽组定义同步
        registrar.playToClient(
            WeaponModSlotSyncS2CPacket.TYPE,
            WeaponModSlotSyncS2CPacket.STREAM_CODEC,
            WeaponModSlotSyncS2CPacket::handle);
        // 爆头/弱点规则表同步（仅客户端 F3+B 调试叠加层读取）
        registrar.playToClient(
            HeadshotRuleSyncS2CPacket.TYPE,
            HeadshotRuleSyncS2CPacket.STREAM_CODEC,
            HeadshotRuleSyncS2CPacket::handle);
        // 裂罅碎银有效条目同步（供客户端 JEI 显示产物与概率）
        registrar.playToClient(
            RiftSilverSyncS2CPacket.TYPE,
            RiftSilverSyncS2CPacket.STREAM_CODEC,
            RiftSilverSyncS2CPacket::handle);
        // 0.3.0：工作台商店载荷（原 XLCC WorkbenchNet 下沉）
        WorkbenchNet.register(registrar);
        Xlvlib.LOGGER.debug("xlvlib: 网络包已注册，协议版本 {}", PROTOCOL_VERSION);
    }

    /** 把配置全文发给单个玩家。 */
    public static void sendToPlayer(final ServerPlayer player, final SyncLibConfigS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    /** 按源下发通用物品变体定义快照（0.2.0 新通用层）。 */
    public static void sendToPlayer(final ServerPlayer player, final ItemVariantSyncS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    /** 下发数据包武器改装槽组定义层。 */
    public static void sendToPlayer(final ServerPlayer player, final WeaponModSlotSyncS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    /** 下发服务端当前生效的爆头/弱点规则表，仅用于客户端 F3+B 调试叠加层。 */
    public static void sendToPlayer(final ServerPlayer player, final HeadshotRuleSyncS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    /** 下发服务端当前有效的裂罅碎银条目快照（客户端 JEI 展示产物与概率用）。 */
    public static void sendToPlayer(final ServerPlayer player, final RiftSilverSyncS2CPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
    }
}
