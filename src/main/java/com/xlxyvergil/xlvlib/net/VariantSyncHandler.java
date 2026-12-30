package com.xlxyvergil.xlvlib.net;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 变体定义的网络同步：服务端下发 / 客户端落表（0.3.0 只剩通用物品变体源）。
 *
 * <p><b>为什么必须下发：</b>客户端资源管理器只暴露 {@code assets/}，读不到
 * {@code data/<命名空间>/<源目录>/}；客户端自己读 jar 只会得到空表。因此服务端在
 * {@link OnDatapackSyncEvent}（玩家登录 + {@code /reload}）时把整张表发给玩家。</p>
 *
 * <p>挂在 game bus 上（由 {@code Xlvlib} 构造器显式注册）。通用物品变体按源逐个下发；
 * 即使该源为空也发送（空表成功加载要照实清客户端缓存）。</p>
 */
public final class VariantSyncHandler {

    /** 同步来源标签，只用于落表日志。 */
    public static final String SOURCE_NAME = "server";

    /** 解析网络包里的 JSON 文本用；行为与数据包路径的 Gson 一致。 */
    private static final Gson GSON = new Gson();

    private VariantSyncHandler() {
    }

    @SubscribeEvent
    public static void onDatapackSync(final OnDatapackSyncEvent event) {
        final ServerPlayer single = event.getPlayer();
        if (single != null) {
            sendToPlayer(single);
            return;
        }
        for (ServerPlayer online : event.getPlayerList().getPlayers()) {
            sendToPlayer(online);
        }
    }

    private static void sendToPlayer(final ServerPlayer player) {
        for (ItemVariantDatapackSource source : ItemVariantDatapackSource.sources()) {
            final Map<ResourceLocation, String> sourceRaw = source.allRawJson();
            if (sourceRaw.size() > ItemVariantSyncS2CPacket.MAX_ENTRIES) {
                Xlvlib.LOGGER.warn("xlvlib: 通用物品变体[{}]条目过多（{} > {}），跳过同步",
                        source.directory(), sourceRaw.size(), ItemVariantSyncS2CPacket.MAX_ENTRIES);
                continue;
            }
            LibNet.sendToPlayer(player, new ItemVariantSyncS2CPacket(source.directory(), sourceRaw));
            Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步通用物品变体[{}] {} 条",
                    player.getName().getString(), source.directory(), sourceRaw.size());
        }
        // 槽组定义：下发服务端已冻结的代码注册表完整快照（内置三组 + 各模组代码注册组）；
        // 客户端严格整体替换为服务端快照。数据包不再参与槽组定义。
        final Map<ResourceLocation, String> slotRaw = com.xlxyvergil.xlvlib.weapon.WeaponModSlotSync.snapshotRawForSync();
        LibNet.sendToPlayer(player, new WeaponModSlotSyncS2CPacket(slotRaw));
        Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步武器改装槽组 {} 条",
                player.getName().getString(), slotRaw.size());
        // 裂罅碎银有效条目：在上述变体定义之后下发，客户端据此重建物品栈并显示概率（JEI）。
        // 即使为空也发送（空表会清空客户端旧快照）。
        final java.util.List<com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced.Entry> riftSilverEntries =
                com.xlxyvergil.xlvlib.riftsilver.RiftSilverEntries.INSTANCE.syncedEntries();
        LibNet.sendToPlayer(player, new RiftSilverSyncS2CPacket(riftSilverEntries));
        Xlvlib.LOGGER.debug("xlvlib: 已向 {} 同步裂罅碎银条目 {} 条",
                player.getName().getString(), riftSilverEntries.size());
    }

    /**
     * 新通用层：客户端收到按源同步快照（{@code ItemVariantSyncS2CPacket}）后按源落表。
     *
     * <p>说明：<b>空表合法</b>（照实清空本源）；
     * 逐条解析，非对象/异常单条跳过；来源目录未登记 → warn 跳过。</p>
     *
     * @param source  源目录标识（如 {@code weapon_mods}）
     * @param rawById id → 原始 JSON 文本
     */
    public static void onItemSnapshotReceived(String source, Map<ResourceLocation, String> rawById) {
        final ItemVariantDatapackSource target = ItemVariantDatapackSource.byDirectory(source);
        if (target == null) {
            Xlvlib.LOGGER.warn("xlvlib: 收到未登记的通用物品变体源 '{}' 的同步包，已忽略", source);
            return;
        }
        final Map<ResourceLocation, JsonObject> parsed = new LinkedHashMap<>();
        if (rawById != null) {
            for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
                try {
                    final JsonElement element = GSON.fromJson(entry.getValue(), JsonElement.class);
                    if (element == null || !element.isJsonObject()) {
                        Xlvlib.LOGGER.warn("通用物品变体[{}]同步包中的 {} 不是 JSON 对象，已跳过",
                                source, entry.getKey());
                        continue;
                    }
                    parsed.put(entry.getKey(), element.getAsJsonObject());
                } catch (RuntimeException exception) {
                    Xlvlib.LOGGER.warn("通用物品变体[{}]同步包中的 {} 解析失败，已跳过：{}",
                            source, entry.getKey(), exception.toString());
                }
            }
        }
        target.applySnapshot(parsed, SOURCE_NAME);
    }
}
