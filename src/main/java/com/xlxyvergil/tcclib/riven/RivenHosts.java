package com.xlxyvergil.tcclib.riven;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 裂罅宿主物品注册表：裂罅揭示 / 生成 / 展示时需要产出「已揭示的裂罅」物品。
 *
 * <p>TCCLib 注册基础父卡宿主 {@code tcclib:riven}（优先级 0，仅基础通用型 {@code riven_general}）；
 * 内容模组在入口注册自己的 8 类型定制卡片宿主与支持的裂罅类型（更高优先级者成为 {@link #primary()}），
 * 生成结果与变体命名空间随之使用主宿主。</p>
 *
 * <p>1.21.1：物品注册表走 {@link BuiltInRegistries#ITEM}，按 id 直接取物品实例（未注册时返回 AIR）。</p>
 */
public final class RivenHosts {

    public record Host(ResourceLocation itemId, int priority, Set<RivenType> supportedTypes) {
        public Host {
            supportedTypes = Set.copyOf(supportedTypes);
        }
    }

    private static final List<Host> HOSTS = new CopyOnWriteArrayList<>();

    static {
        register(ResourceLocation.fromNamespaceAndPath("tcclib", "riven"), 0, Set.of(RivenType.GENERAL));
    }

    private RivenHosts() {
    }

    public static void register(ResourceLocation itemId, int priority) {
        register(itemId, priority, Set.copyOf(EnumSet.allOf(RivenType.class)));
    }

    /** 登记宿主及其支持的裂罅类型（基础库默认只支持通用型，内容扩展通常支持全部类型）。 */
    public static void register(ResourceLocation itemId, int priority, Set<RivenType> supportedTypes) {
        for (Host host : HOSTS) {
            if (host.itemId().equals(itemId)) {
                return;
            }
        }
        HOSTS.add(new Host(itemId, priority, supportedTypes == null ? Set.of() : supportedTypes));
        List<Host> sorted = new ArrayList<>(HOSTS);
        sorted.sort(Comparator.comparingInt(Host::priority).reversed()
                .thenComparing(h -> h.itemId().toString()));
        HOSTS.clear();
        HOSTS.addAll(sorted);
    }

    /** 当前主宿主的物品 id。 */
    public static ResourceLocation primaryId() {
        Host host = resolvePrimary();
        return host == null ? ResourceLocation.fromNamespaceAndPath("tcclib", "riven") : host.itemId();
    }

    /** 当前主宿主的命名空间（决定新生成裂罅的变体 id 命名空间）。 */
    public static String namespace() {
        return primaryId().getNamespace();
    }

    /** 当前主宿主物品实例；尚未注册时返回 AIR。 */
    public static Item primary() {
        for (Host host : HOSTS) {
            Item item = BuiltInRegistries.ITEM.get(host.itemId());
            if (item != null && item != Items.AIR) {
                return item;
            }
        }
        return Items.AIR;
    }

    private static Host resolvePrimary() {
        for (Host host : HOSTS) {
            Item item = BuiltInRegistries.ITEM.get(host.itemId());
            if (item != null && item != Items.AIR) {
                return host;
            }
        }
        return null;
    }

    /** 当前主宿主是否支持生成该裂罅类型。 */
    public static boolean primarySupports(@Nullable RivenType type) {
        if (type == null) {
            return false;
        }
        Host host = resolvePrimary();
        return host != null && host.supportedTypes().contains(type);
    }
}
