package com.xlxyvergil.xlvlib.riftsilver;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端下发给客户端的裂罅碎银有效条目快照（JEI 展示用）。
 *
 * <p>客户端资源管理器只暴露 {@code assets/}，读不到 {@code data/<命名空间>/rift_silver/entries.json}，
 * 所以服务端在数据包同步（登录 + {@code /reload}）时通过
 * {@code RiftSilverSyncS2CPacket} 下发当前有效条目，本类整体替换保存。
 * 总权重由条目自身累加得出，与服务端 {@link RiftSilverEntries#draw} 的口径一致。</p>
 */
public final class RiftSilverSynced {

    /** 一条有效产出条目：宿主物品、变体 ID 与正整数权重。 */
    public record Entry(ResourceLocation item, ResourceLocation variant, int weight) { }

    private static volatile List<Entry> entries = List.of();
    private static volatile int totalWeight;

    private RiftSilverSynced() {
    }

    public static List<Entry> entries() {
        return entries;
    }

    public static int totalWeight() {
        return totalWeight;
    }

    /** 整体替换快照；空表合法（清空）。权重非正或字段缺失的条目被丢弃。 */
    public static void apply(List<Entry> nextEntries) {
        List<Entry> clean = new ArrayList<>();
        int sum = 0;
        if (nextEntries != null) {
            for (Entry entry : nextEntries) {
                if (entry == null || entry.item() == null || entry.variant() == null || entry.weight() <= 0) {
                    continue;
                }
                long next = (long) sum + entry.weight();
                if (next > Integer.MAX_VALUE) {
                    continue;
                }
                clean.add(entry);
                sum = (int) next;
            }
        }
        entries = List.copyOf(clean);
        totalWeight = sum;
    }
}
