package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * XLVLib 统一创造页登记表。
 *
 * <p>内容模组在<b>模组构造期</b>（{@code RegisterEvent} 之前）调用
 * {@link #register(ResourceLocation, Consumer, Supplier)}，只声明页的标题/图标与要展示的条目；
 * 之后三件事全部由 Lib 在运行期决定，内容模组不再写任何排序或相对位置代码：</p>
 * <ol>
 *   <li><b>页注册</b>：Lib 在 {@code RegisterEvent}({@code Registries.CREATIVE_MODE_TAB}) 里统一
 *       注册所有已登记的页（无需各模组自己写 {@code RegisterEvent} / {@code DeferredRegister}）。</li>
 *   <li><b>页内条目排序</b>：Lib 用 {@link CreativeTabWeaponMods#sortedStacks(java.util.Collection)}
 *       对每个页的条目统一排序（宿主物品注册序 → 稀有度 → 限定分组 → 变体 id → NBT）。</li>
 *   <li><b>页间相邻</b>（Malum 方式）：本家族所有页的 id path 一律以 {@link #PATH_PREFIX}
 *       开头（见 {@link #pageId(String, String)}），落在同一段连续的字典序区间内，其它模组的页
 *       不可能落在两环之间；Lib 把本次实际登记到的页按「Lib 自己的页 → 模组命名空间字典序 →
 *       同模组内页名字典序」排成一条链，第一页锚在原版最后一个页 {@code spawn_eggs} 之后，
 *       后续每页 {@code withTabsBefore(前一页)}（并反向 {@code withTabsAfter(后一页)}），
 *       因此这些页天然相邻；跨模组 id 全部在运行期从登记表里取，不需要硬编码。</li>
 * </ol>
 *
 * <p><b>装哪些模组就链哪些页</b>：某模组不装时它的页不在登记表里，链自动跳过，不会出现指向
 * 不存在 id 的悬空约束。</p>
 *
 * <p><b>decorator 约定</b>：只允许设置标题、图标、标签颜色、背景贴图等外观字段；
 * 不要在里面调用 {@code displayItems} 或 {@code withTabsBefore/withTabsAfter}，这些由 Lib 接管。</p>
 */
public final class LibCreativeTabs {

    /**
     * 本家族创造页 id 的私有 path 前缀。
     * Forge/NeoForge 同层排序用 {@code ResourceLocation#compareTo}（先 path 再 namespace），
     * 所有页共用这个前缀就把本家族页圈进一段不会被其它模组页插入的连续区间（同 Malum 的 {@code malum_*}）。
     */
    public static final String PATH_PREFIX = "xlfam_";

    private record Entry(ResourceLocation id,
                         Consumer<CreativeModeTab.Builder> decorator,
                         Supplier<List<ItemStack>> entries) { }

    private static final List<Entry> REGISTERED = new ArrayList<>();

    private LibCreativeTabs() {
    }

    /** 本家族创造页的注册 id：{@code <模组命名空间>:xlfam_<页名>}。 */
    public static ResourceLocation pageId(String namespace, String pageName) {
        return ResourceLocation.fromNamespaceAndPath(namespace, PATH_PREFIX + pageName);
    }

    /**
     * 登记一个创造页。
     *
     * @param id        页的注册 id（模组自己的命名空间 + 路径）
     * @param decorator 外观设置（标题/图标等），不得设置 {@code displayItems} 或页间约束
     * @param entries   页内条目供应商；每次重建页时求值一次，返回 null/空视为空页
     */
    public static void register(ResourceLocation id,
                                Consumer<CreativeModeTab.Builder> decorator,
                                Supplier<List<ItemStack>> entries) {
        if (id == null || decorator == null || entries == null) {
            Xlvlib.LOGGER.warn("创造页登记参数不完整，已忽略: id={}", id);
            return;
        }
        synchronized (REGISTERED) {
            for (Entry existing : REGISTERED) {
                if (existing.id().equals(id)) {
                    Xlvlib.LOGGER.warn("创造页 {} 重复登记，已忽略后一次", id);
                    return;
                }
            }
            REGISTERED.add(new Entry(id, decorator, entries));
        }
    }

    /** 由 {@link Xlvlib} 构造器挂到 mod 总线（{@code RegisterEvent}）。 */
    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) {
            return;
        }
        List<Entry> sorted;
        synchronized (REGISTERED) {
            sorted = new ArrayList<>(REGISTERED);
        }
        // 链序规则：Lib 自己的页第一 → 其余按模组命名空间字典序 → 同模组内按页名（id path）字典序。
        sorted.sort(Comparator
                .comparingInt((Entry entry) -> Xlvlib.MODID.equals(entry.id().getNamespace()) ? 0 : 1)
                .thenComparing(entry -> entry.id().getNamespace())
                .thenComparing(entry -> entry.id().getPath())
                .thenComparing(Entry::id));
        List<String> chain = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Entry entry = sorted.get(i);
            ResourceLocation previous = i == 0 ? null : sorted.get(i - 1).id();
            ResourceLocation next = i + 1 < sorted.size() ? sorted.get(i + 1).id() : null;
            event.register(Registries.CREATIVE_MODE_TAB, entry.id(), () -> build(entry, previous, next));
            chain.add(entry.id().toString());
        }
        Xlvlib.LOGGER.info("XLVLib 已注册 {} 个创造页，相邻链: {}", sorted.size(), chain);
    }

    private static CreativeModeTab build(Entry entry, @Nullable ResourceLocation previous, @Nullable ResourceLocation next) {
        CreativeModeTab.Builder builder = CreativeModeTab.builder();
        // 位置：整条链锚在原版最后一个页 spawn_eggs 之后，再逐页串联。
        // withTabsBefore(X) = X 在本页之前；withTabsAfter(Y) = Y 在本页之后。
        if (previous == null) {
            builder.withTabsBefore(CreativeModeTabs.SPAWN_EGGS);
        } else {
            builder.withTabsBefore(previous);
        }
        if (next != null) {
            builder.withTabsAfter(next);
        }
        entry.decorator().accept(builder);
        builder.displayItems((parameters, output) -> {
            List<ItemStack> stacks = entry.entries().get();
            for (ItemStack stack : CreativeTabWeaponMods.sortedStacks(stacks)) {
                if (stack.getCount() != 1) {
                    stack.setCount(1);
                }
                output.accept(stack);
            }
        });
        return builder.build();
    }
}
