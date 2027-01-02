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
    public record Tab(ResourceLocation id, String translationKey, int button) {}
    private static final Map<Integer, BiConsumer<ServerPlayer, WorkbenchCoreBlockEntity>> OPEN = new HashMap<>();
    private static volatile List<Tab> tabs = List.of();
    private static boolean frozen;

    public static final List<ResourceLocation> BUILTIN = List.of("buy", "sell", "upgrade", "mod").stream()
            .map(path -> ResourceLocation.fromNamespaceAndPath("xlvlib", path)).toList();
    private static final Map<ResourceLocation, NativePage> LOCAL = new HashMap<>();
    private static final Map<Integer, ResourceLocation> SHOPS = new HashMap<>();
    private static final Map<ResourceLocation, Integer> SHOP_BUTTONS = new HashMap<>();

    /** Both logical sides during construction. Never invokes a legacy opener. */
    public static synchronized void registerNative(NativePage page) {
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
        add(page.id(), page.translationKey(), page.button());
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
    public static synchronized void registerShop(ResourceLocation id, String key, int button) {
        Objects.requireNonNull(id);
        add(id, key, button);
        SHOPS.put(button, id);
        SHOP_BUTTONS.put(id, button);
    }

    /** Four extension positions maximum. The server opener must synchronously open a separate menu. */
    public static synchronized void register(ResourceLocation id, String key, int button,
            BiConsumer<ServerPlayer, WorkbenchCoreBlockEntity> opener) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(opener);
        add(id, key, button);
        OPEN.put(button, opener);
    }
    private static void add(ResourceLocation id, String key, int button) {
        if (frozen) throw new IllegalStateException("Teshin pages frozen");
        if (button < 64 || button > 127 || key.isBlank() || tabs.size() >= 4 || BUILTIN.contains(id)
                || tabs.stream().anyMatch(t -> t.id().equals(id) || t.button() == button))
            throw new IllegalArgumentException(id.toString());
        var next = new ArrayList<>(tabs);
        next.add(new Tab(id, key, button));
        next.sort(Comparator.comparingInt(Tab::button));
        tabs = List.copyOf(next);
    }
    @SubscribeEvent public static synchronized void freeze(FMLLoadCompleteEvent event) { frozen = true; }
    public static List<Tab> tabs() { return tabs; }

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
