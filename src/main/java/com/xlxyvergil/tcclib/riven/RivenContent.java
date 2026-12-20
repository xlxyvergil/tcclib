package com.xlxyvergil.tcclib.riven;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * 裂罅内容扩展点：TCCLib 只提供揭示/循环引擎与工作台，不注册具体的裂罅道具。
 *
 * <p>TCCLib 不注册任何裂罅卡或未揭秘物品；内容模组注册自己的未揭秘裂罅（更高优先级作为 JEI 展示/默认代表），
 * 所有已登记的未揭秘物品都能被工作台接受。已揭示裂罅宿主通过
 * {@link RivenHosts#register(ResourceLocation, int)} 登记。</p>
 */
public final class RivenContent {

    public record Entry(ResourceLocation id, int priority, Supplier<? extends Item> supplier) {
    }

    private static final List<Entry> ENTRIES = new java.util.concurrent.CopyOnWriteArrayList<>();

    private RivenContent() {
    }

    /** 登记/覆盖一个未揭秘裂罅物品（延迟到注册表就绪后再取实例）。同一 id 只保留最后一次登记。 */
    public static void registerUnidentified(@Nullable ResourceLocation id, int priority,
                                            @Nullable Supplier<? extends Item> supplier) {
        if (id == null || supplier == null) {
            return;
        }
        synchronized (ENTRIES) {
            ENTRIES.removeIf(e -> e.id().equals(id));
            ENTRIES.add(new Entry(id, priority, supplier));
            List<Entry> sorted = new ArrayList<>(ENTRIES);
            sorted.sort(Comparator.comparingInt(Entry::priority).reversed().thenComparing(e -> e.id().toString()));
            ENTRIES.clear();
            ENTRIES.addAll(sorted);
        }
    }

    /** 展示用主未揭秘裂罅：优先级最高且已注册的物品；尚未注册时返回 AIR。 */
    public static Item unidentifiedItem() {
        for (Entry entry : ENTRIES) {
            Item item = entry.supplier().get();
            if (item != null && item != Items.AIR) {
                return item;
            }
        }
        return Items.AIR;
    }

    /** 该栈是否为任意已登记的未揭秘裂罅（库基础版与各扩展自定义版都接受）。 */
    public static boolean isUnidentified(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (Entry entry : ENTRIES) {
            Item item = entry.supplier().get();
            if (item != null && item != Items.AIR && stack.is(item)) {
                return true;
            }
        }
        return false;
    }
}
