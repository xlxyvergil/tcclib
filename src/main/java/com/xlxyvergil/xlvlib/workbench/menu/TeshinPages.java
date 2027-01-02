package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.workbench.WorkbenchCoreBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.network.NetworkHooks;
import java.util.*;
import java.util.function.BiConsumer;

/** Register on both sides during construction/common setup. Stable vanilla button IDs, not load order. */
@Mod.EventBusSubscriber(modid = "xlvlib", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TeshinPages {
    private TeshinPages() {}
    /** 页签描述：{@code order} 是注册方自己声明的标签栏显示顺序（升序，越小越靠左）。 */
    public record Tab(ResourceLocation id, String translationKey, int button, int order) {}
    private static final Map<Integer, BiConsumer<ServerPlayer, WorkbenchCoreBlockEntity>> OPEN = new HashMap<>();
    private static volatile List<Tab> tabs = List.of();
    private static boolean frozen;

    public static final List<ResourceLocation> BUILTIN = List.of("buy", "sell", "upgrade", "mod").stream()
            .map(path -> ResourceLocation.fromNamespaceAndPath("xlvlib", path)).toList();
    /** 内置页签的语言键，下标与 {@link #BUILTIN} 一致（button 号 = 下标）。 */
    private static final List<String> BUILTIN_KEYS = List.of(
            "xlvlib.shop.tab.buy", "xlvlib.shop.tab.sell", "xlvlib.shop.tab.upgrade", "xlvlib.shop.tab.mod");
    /**
     * 内置页签的显示顺序锚点（数值越小越靠左）。本库占用 0、13、24、35，相邻内置页之间留了空位，
     * 扩展页注册时传入自己的 order 插进这些空位，例如 {@code ORDER_BUY + 1} 紧跟购买页之后、
     * {@code ORDER_MOD + 1} 紧跟改装页之后；扩展页之间的先后由各自传入的 order 决定。
     */
    public static final int ORDER_BUY = 0;
    public static final int ORDER_SELL = 13;
    public static final int ORDER_UPGRADE = 24;
    public static final int ORDER_MOD = 35;
    private static final int[] BUILTIN_ORDERS = { ORDER_BUY, ORDER_SELL, ORDER_UPGRADE, ORDER_MOD };
    private static final Map<ResourceLocation, NativePage> LOCAL = new HashMap<>();
    private static final Map<Integer, ResourceLocation> SHOPS = new HashMap<>();
    private static final Map<ResourceLocation, Integer> SHOP_BUTTONS = new HashMap<>();

    /** Both logical sides during construction. Never invokes a legacy opener. */
    public static synchronized void registerNative(NativePage page, int order) {
        if (frozen) throw new IllegalStateException("Teshin pages frozen");
        if (page.slots().isEmpty() || page.slots().size() > 64 || page.id().toString().length() > 64)
            throw new IllegalArgumentException(page.id().toString());
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        int ordinal = 0;
        for (var s : page.slots()) {
            if (s.ordinal() != ordinal++ || s.group() == null || s.group().toString().length() > 64
                    || s.index() != counts.merge(s.group(), 1, Integer::sum) - 1
                    || s.translationKey() == null || s.translationKey().isBlank())
                throw new IllegalArgumentException("Invalid local slot " + s);
        }
        add(page.id(), page.translationKey(), page.button(), order);
        LOCAL.put(page.id(), page);
    }

    public static synchronized NativePage nativePage(ResourceLocation id) { return LOCAL.get(id); }
    public static synchronized List<NativePage> nativePages() {
        return tabs.stream().map(t -> LOCAL.get(t.id())).filter(Objects::nonNull).toList();
    }
    public static synchronized int tab(ResourceLocation id) {
        int builtIn = BUILTIN.indexOf(id);
        if (builtIn >= 0) return builtIn;
        var page = LOCAL.get(id);
        if (page != null) return page.button();
        Integer shop = SHOP_BUTTONS.get(id);
        return shop == null ? -1 : shop;
    }
    /** 扩展商店占用的标签按钮号对应的商店 ID；普通扩展页或内置页返回 null。 */
    public static synchronized ResourceLocation shopId(int tab) { return SHOPS.get(tab); }
    /** 该标签号是否对应原生改装面板页，而不是商店页或普通扩展页。 */
    public static synchronized boolean isNativeTab(int tab) {
        ResourceLocation id = pageId(tab);
        return id != null && LOCAL.containsKey(id);
    }
    public static ResourceLocation pageId(int tab) {
        if (tab >= 0 && tab < BUILTIN.size()) return BUILTIN.get(tab);
        return tabs.stream().filter(t -> t.button() == tab).map(Tab::id).findFirst().orElse(null);
    }

    /** 注册由 Lib 购买页承载的商店标签；商品由数据包 shop 字段归属到该 ID。 */
    public static synchronized void registerShop(ResourceLocation id, String key, int button, int order) {
        Objects.requireNonNull(id);
        add(id, key, button, order);
        SHOPS.put(button, id);
        SHOP_BUTTONS.put(id, button);
    }

    /** Four extension positions maximum. The server opener must synchronously open a separate menu. */
    public static synchronized void register(ResourceLocation id, String key, int button, int order,
            BiConsumer<ServerPlayer, WorkbenchCoreBlockEntity> opener) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(opener);
        add(id, key, button, order);
        OPEN.put(button, opener);
    }
    private static void add(ResourceLocation id, String key, int button, int order) {
        if (frozen) throw new IllegalStateException("Teshin pages frozen");
        if (button < 64 || button > 127 || key.isBlank() || tabs.size() >= 4 || BUILTIN.contains(id)
                || tabs.stream().anyMatch(t -> t.id().equals(id) || t.button() == button))
            throw new IllegalArgumentException(id.toString());
        var next = new ArrayList<>(tabs);
        next.add(new Tab(id, key, button, order));
        next.sort(Comparator.comparingInt(Tab::order).thenComparingInt(Tab::button));
        tabs = List.copyOf(next);
    }
    @SubscribeEvent public static synchronized void freeze(FMLLoadCompleteEvent event) { frozen = true; }
    public static List<Tab> tabs() { return tabs; }

    /**
     * 标签栏从左到右的显示顺序：全部页签（内置 + 扩展）按各自声明的 order 升序排列，
     * order 相同再按 button 号升序；内置页的 order 为 {@link #ORDER_BUY}、{@link #ORDER_SELL}、
     * {@link #ORDER_UPGRADE}、{@link #ORDER_MOD}。追加类模组在注册自己的页签时传入 order，
     * 由模组自己决定位置，库不替它们排位。
     *
     * <p>只影响显示位次与标签文字；页签身份（button 号）仍由 {@link #BUILTIN} 下标与注册时传入的
     * button 决定，服务端选页、按钮点击与数据包商店归属都不受影响。</p>
     */
    public static synchronized List<Tab> displayTabs() {
        List<Tab> ordered = new ArrayList<>();
        for (int i = 0; i < BUILTIN.size(); i++) {
            ordered.add(new Tab(BUILTIN.get(i), BUILTIN_KEYS.get(i), i, BUILTIN_ORDERS[i]));
        }
        ordered.addAll(tabs);
        ordered.sort(Comparator.comparingInt(Tab::order).thenComparingInt(Tab::button));
        return List.copyOf(ordered);
    }

    public static boolean valid(ServerPlayer player, WorkbenchCoreBlockEntity core) {
        if (core == null || core.isRemoved() || core.getLevel() != player.level() || !player.isAlive()
                || player.hasDisconnected() || player.isSpectator()) return false;
        var pos = core.getBlockPos();
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= 16 && player.level().hasChunkAt(pos)
                && player.level().getBlockState(pos).is(LibContent.TESHIN_WORKBENCH.get())
                && player.level().getBlockEntity(pos) == core;
    }

    static boolean open(ServerPlayer player, WorkbenchCoreBlockEntity core, int button) {
        var opener = OPEN.get(button);
        if (opener == null || !valid(player, core)) return false;
        transferCursor(player, () -> opener.accept(player, core));
        return true;
    }

    /** Caller must check current extension menu ownership before returning. */
    public static void back(ServerPlayer player, WorkbenchCoreBlockEntity core) {
        if (!valid(player, core)) return;
        var pos = core.getBlockPos();
        transferCursor(player, () -> NetworkHooks.openScreen(player, new TeshinShopMenuProvider(pos), pos));
    }

    /** Leave all other inputs for the source menu's normal removed/clearContainer path. */
    public static void transferCursor(ServerPlayer player, Runnable change) {
        handoff(() -> player.containerMenu.getCarried(), s -> player.containerMenu.setCarried(s),
                ItemStack.EMPTY, ItemStack::isEmpty, change, s -> player.getInventory().placeItemBackInInventory(s),
                () -> player.containerMenu.sendAllDataToRemote());
    }

    static <T> void handoff(java.util.function.Supplier<T> cursor, java.util.function.Consumer<T> set,
                            T empty, java.util.function.Predicate<T> isEmpty, Runnable change,
                            java.util.function.Consumer<T> overflow, Runnable sync) {
        T held = cursor.get();
        set.accept(empty);
        try {
            change.run();
        } finally {
            if (!isEmpty.test(held)) {
                if (isEmpty.test(cursor.get())) set.accept(held);
                else overflow.accept(held);
            }
            sync.run();
        }
    }
}
