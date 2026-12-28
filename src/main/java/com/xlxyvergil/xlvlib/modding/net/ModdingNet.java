package com.xlxyvergil.xlvlib.modding.net;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * XLCC 独立的改装网络通道 {@code xlcc:modding}（协议版本 {@code "1"}）。
 *
 * <p>与 XLVLib 的 {@code xlvlib:main}（变体原始 JSON / 槽组同步，协议 8）和 {@code xlvlib:workbench}
 * （泰辛商店，协议 6）完全独立：不改它们的版本、包表或字段。本通道所有包都由 XLCC 自己的服务端/客户端
 * 处理器消费；服务端权威，客户端只发意图。</p>
 *
 * <p>{@link #init()} 幂等（在 {@link Xlcc} 构造器调用，两端都会执行），重复调用只注册一次。
 * 包 id 按注册顺序固定分配，以后新增包只能追加在末尾：</p>
 * <ul>
 *   <li>0 {@link CatalyzeC2SPacket}（C→S）</li>
 *   <li>1 {@link SetPolarityC2SPacket}（C→S）</li>
 *   <li>2 {@link ModdingResultS2CPacket}（S→C）</li>
 * </ul>
 */
public final class ModdingNet {

    /** {@code xlcc:modding} 的协议版本。 */
    public static final String PROTOCOL_VERSION = "1";

    /** 通道 id：{@code xlcc:modding}。 */
    public static final ResourceLocation CHANNEL_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding");

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_ID,
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean initialized;

    private ModdingNet() {
    }

    /** 幂等注册三个包（两端通用；不触碰 XLVLib 的通道）。 */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        int id = 0;
        CHANNEL.registerMessage(id++, CatalyzeC2SPacket.class,
                CatalyzeC2SPacket::encode,
                CatalyzeC2SPacket::decode,
                CatalyzeC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, SetPolarityC2SPacket.class,
                SetPolarityC2SPacket::encode,
                SetPolarityC2SPacket::decode,
                SetPolarityC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id, ModdingResultS2CPacket.class,
                ModdingResultS2CPacket::encode,
                ModdingResultS2CPacket::decode,
                ModdingResultS2CPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 客户端 → 服务端：请求对当前打开的泰辛商店武器执行催化（只带意图，不带材料/价格/NBT）。 */
    public static void sendCatalyze(int requestId, int containerId) {
        CHANNEL.sendToServer(new CatalyzeC2SPacket(requestId, containerId));
    }

    /** 客户端 → 服务端：请求把当前打开菜单里武器的某个槽位设置为指定有效极性（只带意图）。 */
    public static void sendSetPolarity(int requestId, int containerId, ResourceLocation group, int index,
                                       int polarityId) {
        CHANNEL.sendToServer(new SetPolarityC2SPacket(requestId, containerId, group, index, polarityId));
    }

    /** 服务端 → 客户端：回传一次请求的终态结果（由 {@code ModdingServerHandler} 调用）。 */
    public static void sendResult(ServerPlayer player, int requestId, int action, int containerId,
                                  ModdingResultS2CPacket.Status status) {
        if (player == null || status == null) {
            return;
        }
        CHANNEL.sendTo(new ModdingResultS2CPacket(requestId, action, containerId, status.ordinal()),
                player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
    }
}
