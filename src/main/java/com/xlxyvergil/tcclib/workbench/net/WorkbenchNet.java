package com.xlxyvergil.tcclib.workbench.net;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.Optional;

/**
 * 泰辛商店的网络通道（本工程新建，不新开第二个 channel：全部包都在这条 {@code tcc:main} 上）。
 *
 * <p>{@code Tcc.java} 是别的切片在维护的入口文件，这里不改它：通道由 {@link NetworkSetup}
 * 在 {@link net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent} 里初始化（两侧都会触发），
 * 既保证在任何玩家连入之前完成注册，又不需要动 mod 构造器。</p>
 *
 * <p>包 id 从 0 起按注册顺序分配，与其它 mod 无关（simple channel 按 channel 隔离）；
 * 以后加包一律往后追加，不要插入。</p>
 */
public final class WorkbenchNet {

    /**
     * 协议版本：新增/改动包的字段后必须 +1（与 xlvergilbaubles 的 {@code XlvbNet.PROTOCOL} 同一套写法）。
     * 1 → 2：新增商店货币同步包（6 版已删除）。
     * 2 → 3：新增 {@link ShopSellC2SPacket}。
     * 3 → 4：新增 {@link ShopSaleListS2CPacket}，出售区改为动态列表（不再有定长容器与「已满」）。
     * 4 → 5：新增 {@link ShopUpgradeC2SPacket}（强化页的升级 / 取出）。
     * 5 → 6：删除商店货币同步包（货币改由数据包的每条商品决定）；
     *        购买包改为按商品配方 id 发送。
     */
    private static final String PROTOCOL_VERSION = "6";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Tcclib.MODID, "workbench"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static int packetId;
    private static boolean initialized;

    private WorkbenchNet() {
    }

    /** 幂等：重复调用只注册一次（FMLCommonSetupEvent 在两侧各触发一次）。 */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        CHANNEL.registerMessage(packetId++, ShopBuyC2SPacket.class,
                ShopBuyC2SPacket::encode,
                ShopBuyC2SPacket::decode,
                ShopBuyC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, ShopResultS2CPacket.class,
                ShopResultS2CPacket::encode,
                ShopResultS2CPacket::decode,
                ShopResultS2CPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, ShopSellC2SPacket.class,
                ShopSellC2SPacket::encode,
                ShopSellC2SPacket::decode,
                ShopSellC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, ShopSaleListS2CPacket.class,
                ShopSaleListS2CPacket::encode,
                ShopSaleListS2CPacket::decode,
                ShopSaleListS2CPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // 追加在最后：包 id 按注册顺序分配，插入会让旧客户端按错表解包
        CHANNEL.registerMessage(packetId++, ShopUpgradeC2SPacket.class,
                ShopUpgradeC2SPacket::encode,
                ShopUpgradeC2SPacket::decode,
                ShopUpgradeC2SPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** 客户端下单：把购物车里的「商品配方 id + 数量」发给服务端（只应在客户端调用）。 */
    public static void sendShopBuy(List<ShopBuyC2SPacket.Line> lines) {
        CHANNEL.sendToServer(new ShopBuyC2SPacket(List.copyOf(lines)));
    }

    /** 客户端确认购买成功，令客户端清空购物车。 */
    public static void sendShopResult(ServerPlayer player) {
        CHANNEL.sendTo(new ShopResultS2CPacket(true), player.connection.connection,
                NetworkDirection.PLAY_TO_CLIENT);
    }

    /** 客户端在出售页的操作（只应在客户端调用）：action 见 {@link ShopSellC2SPacket}。 */
    public static void sendShopSell(int action, int index) {
        CHANNEL.sendToServer(new ShopSellC2SPacket(action, index));
    }

    /** 客户端在强化页的操作（只应在客户端调用）：action 见 {@link ShopUpgradeC2SPacket}。 */
    public static void sendShopUpgrade(int action, int value) {
        CHANNEL.sendToServer(new ShopUpgradeC2SPacket(action, value));
    }

    /**
     * 服务端把当前出售区列表整份发给玩家（放入 / 退回 / 出售 / 客户端请求时各发一次）。
     *
     * <p>发送前 {@link List#copyOf}：避免网络线程在真正写出之前读到一份正在被事务改动的列表。</p>
     */
    public static void sendSaleList(ServerPlayer player, List<ItemStack> items) {
        CHANNEL.sendTo(new ShopSaleListS2CPacket(List.copyOf(items)), player.connection.connection,
                NetworkDirection.PLAY_TO_CLIENT);
    }
}
