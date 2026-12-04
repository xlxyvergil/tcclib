package com.xlxyvergil.tcclib.util;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * 创造页填充注册表（契约见 SPLIT-PLAN §13.4 的 {@code VariantTabExpander} 底座）。
 *
 * <p>内容模组把自己要展示的 {@link ItemStack}（通常是带变体 NBT 的物品）按创造页注册进来，
 * 由一个共享监听器在 {@link BuildCreativeModeTabContentsEvent} 时统一塞进去。</p>
 *
 * <p><b>为什么用 {@link Supplier}：</b>创造页在每次打开时重建，而变体 stack 可能依赖
 * 数据包（变体定义在服务端加载后才存在）。供应商每次都会重新求值，因此不需要在注册时就知道
 * 有哪些变体；注册动作可以只做一次。</p>
 *
 * <p><b>过滤责任：</b>本类是纯搬运，只丢弃 {@code null} 与空 stack；
 * 「没有合法变体 NBT 的 stack 不进创造页」这一条（§13.10 第 1 条）由变体层
 * （{@code VariantTabExpander}）在供应商内部完成，以免误伤内容模组注册的非变体物品。</p>
 *
 * <p><b>线程：</b>注册表本身线程安全；事件在客户端主线程触发。</p>
 */
public final class TabFillingRegistry {

    private static final Map<ResourceKey<CreativeModeTab>, List<Supplier<List<ItemStack>>>> FILLERS =
            new ConcurrentHashMap<>();

    private TabFillingRegistry() {
    }

    // ------------------------------------------------------------------ 注册

    /**
     * 把一批物品注册到指定创造页。
     *
     * <p>同一个页可以注册多个供应商，按注册顺序依次追加；同一供应商重复注册会重复追加，
     * 调用方（通常是 mod 初始化）负责只注册一次。</p>
     *
     * @param tab      目标创造页的 key，如 {@code CreativeModeTabs.TOOLS_AND_UTILITIES}
     * @param supplier 物品列表供应商；返回 {@code null} 视作空列表
     */
    public static void register(ResourceKey<CreativeModeTab> tab, Supplier<List<ItemStack>> supplier) {
        if (tab == null || supplier == null) {
            return;
        }
        FILLERS.computeIfAbsent(tab, key -> new CopyOnWriteArrayList<>()).add(supplier);
    }

    // ------------------------------------------------------------------ 事件

    /**
     * 统一填充监听器；由 {@link Tcclib} 构造器在 mod 总线上注册一次
     * （{@link BuildCreativeModeTabContentsEvent} 实现了 {@code IModBusEvent}，且只在客户端触发）。
     */
    @SubscribeEvent
    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        List<Supplier<List<ItemStack>>> fillers = FILLERS.get(event.getTabKey());
        if (fillers == null || fillers.isEmpty()) {
            return;
        }
        for (Supplier<List<ItemStack>> filler : fillers) {
            List<ItemStack> stacks;
            try {
                stacks = filler.get();
            } catch (RuntimeException exception) {
                Tcclib.LOGGER.warn("创造页 {} 的填充供应商求值失败，已跳过：{}",
                        event.getTabKey().location(), exception.toString());
                continue;
            }
            if (stacks == null || stacks.isEmpty()) {
                continue;
            }
            for (ItemStack stack : stacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                event.accept(stack);
            }
        }
    }

    // ------------------------------------------------------------------ 查询

    /**
     * 求出某个创造页当前会被追加的全部物品（按注册顺序，已过滤 null/空）。
     * 主要用于调试与测试；正常创造页填充走事件。
     */
    public static List<ItemStack> itemsFor(@Nullable ResourceKey<CreativeModeTab> tab) {
        if (tab == null) {
            return List.of();
        }
        List<Supplier<List<ItemStack>>> fillers = FILLERS.get(tab);
        if (fillers == null || fillers.isEmpty()) {
            return List.of();
        }
        List<ItemStack> result = new ArrayList<>();
        for (Supplier<List<ItemStack>> filler : fillers) {
            List<ItemStack> stacks;
            try {
                stacks = filler.get();
            } catch (RuntimeException exception) {
                continue;
            }
            if (stacks == null) {
                continue;
            }
            for (ItemStack stack : stacks) {
                if (stack != null && !stack.isEmpty()) {
                    result.add(stack);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 清空注册表（仅为测试/重载场景提供，正式流程不要调用）。 */
    public static void clear() {
        FILLERS.clear();
    }
}
