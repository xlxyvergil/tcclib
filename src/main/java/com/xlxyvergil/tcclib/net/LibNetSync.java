package com.xlxyvergil.tcclib.net;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;

/**
 * 配置同步的调度：什么时候把 {@code tcclib-common.toml} 推给客户端、什么时候重算身上已有效果的修饰符。
 *
 * <p>三个触发点：
 * <ol>
 *   <li>玩家登录 → 发一次整份配置，客户端写盘后与本端读同一份配置
 *       （否则客户端会一直用自己的本地配置，工具提示与实际结算不一致）；</li>
 *   <li>tcclib 自己的配置重载 → 广播新全文给所有在线玩家，并重施一遍效果修饰符
 *       （效果修饰符只在施加/等级变化时写入，配置改了它不会自己重算）；</li>
 *   <li>手动 {@link #sendToPlayer(ServerPlayer)}，给需要在其它时机补发的调用方留个入口。</li>
 * </ol></p>
 *
 * <p>本类不是事件监听器自动注册的，由 {@code Tcclib} 构造器显式挂到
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
            Tcclib.LOGGER.warn("tcclib: 取不到本端 COMMON 配置全文，跳过本次配置同步");
            return;
        }
        LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
            new SyncLibConfigS2CPacket(toml));
    }

    /**
     * 玩家登录：把配置发给他。
     *
     * <p>登录事件在玩家数据（含身上药水效果）载入之后触发，所以此时发包客户端就能立即刷新已有效果的修饰符。</p>
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendToPlayer(player);
        }
    }

    /**
     * 配置重载：只认本库自己的 spec，然后广播新配置并重算在线玩家的效果修饰符。
     *
     * <p>为什么重载时要在服务端重施效果修饰符：玩家身上已有的效果实例不会因为配置变化而重建，
     * 属性修饰符还停留在旧数值上；下一级的数值变化只有等效果重新施加才会生效。这里主动重施一遍，
     * 「改配置 → 立即生效」才成立。</p>
     *
     * <p>本线<b>不</b>需要 1.21.1 那条线里的「挡回响」判断：本线灌 spec 的
     * {@code acceptConfig} 不派发事件，唯一会回响的是 {@code FileWatcher} 的异步重载，
     * 而它已由 {@link LibConfig#applySynced(String)} 的幂等挡掉（正文没变就不再写盘，也就不再有重载）。</p>
     */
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
            reapplyLibEffects(player);
        }
    }

    /**
     * 用当前配置重施玩家身上本库效果的属性修饰符。
     *
     * <p>效果的 {@code addAttributeModifiers} 会先按 UUID 移除旧修饰符再按新数值重建，所以不会叠加。</p>
     */
    private static void reapplyLibEffects(ServerPlayer player) {
        List<MobEffectInstance> active = new ArrayList<>(player.getActiveEffects());
        for (MobEffectInstance instance : active) {
            if (instance == null || !LibEffectValues.isLibEffect(instance.getEffect())) {
                continue;
            }
            instance.getEffect().addAttributeModifiers(player, player.getAttributes(), instance.getAmplifier());
        }
    }
}
