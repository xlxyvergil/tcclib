package com.xlxyvergil.xlvlib.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.config.LibConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;


/**
 *
 * <p>三个触发点：
 * <ol>
 *   <li>玩家登录 → 发一次整份配置，客户端写盘后与本端读同一份配置
 *       （否则客户端会一直用自己的本地配置，工具提示与实际结算不一致）；</li>
 *   <li>手动 {@link #sendToPlayer(ServerPlayer)}，给需要在其它时机补发的调用方留个入口。</li>
 * </ol></p>
 *
 * <p>本类不是事件监听器自动注册的，由 {@code Xlvlib} 构造器显式挂到
 * {@code MinecraftForge.EVENT_BUS}（登录）与 mod 事件总线（配置重载）。两个方法都只在服务端有实际动作。</p>
 */
public final class LibNetSync {

    private LibNetSync() {
    }

    /**
     * 把当前服务端的 COMMON 配置全文发给单个玩家。
     *
     * <p>只能在服务端线程调用（{@code PacketDistributor.PLAYER} 与 {@link LibConfig} 都要求服务端上下文）。</p>
     *
     * <p>服务端还没把配置写盘时取不到全文，这时跳过本次下发而不是发空串：
     * 客户端保持自己的本地配置，下一次重载或重连会再同步一次。</p>
     *
     * @param player 目标玩家
     */
    public static void sendToPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        String toml = LibConfig.toTomlString();
        if (toml == null) {
            Xlvlib.LOGGER.warn("xlvlib: 取不到本端 COMMON 配置全文，跳过本次配置同步");
            return;
        }
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
            new SyncLibConfigS2CPacket(toml));
    }

    /**
     * 玩家登录：把配置发给他。
     *
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendToPlayer(player);
        }
    }

    /** 配置重载时广播最新配置。 */
    @SubscribeEvent
    public static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != LibConfig.COMMON_SPEC) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            // 纯客户端重载：本地文件是玩家自己改的，没有服务端可广播；下次进服会被服务端覆盖
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendToPlayer(player);
        }
    }
}
