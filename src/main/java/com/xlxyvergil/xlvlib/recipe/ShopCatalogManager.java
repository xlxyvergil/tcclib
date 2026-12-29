package com.xlxyvergil.xlvlib.recipe;

import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.registry.LibRarities;

import com.xlxyvergil.xlvlib.recipe.ShopEntryRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * 泰辛商店「购买」页的只读商品表。
 *
 * <p>条目本身就是 {@link ShopEntryRecipe}，由原版 {@link RecipeManager} 从
 * {@code data/xlcc/recipe/shop/*.json} 读取，并随原版配方同步到客户端，
 * 所以界面、服务端结算、JEI 三处读的是同一份数据。</p>
 *
 * <p>排序：<b>稀有度固定顺序（common → uncommon → rare → epic → rift_legacy → rift → 未知）</b>，
 * 同稀有度按价格升序，同价按道具 id（注册名的 path，即 modid 之后那段）字典序，再完全相同按配方 id 兜底。
 * 数据包里不需要也不存在手写的排序号。</p>
 *
 * <p>用 path 而不是完整注册名，是因为同 modid 的物品前缀一样，只比 path 才符合直觉；
 * 跨 modid 混排时也只按道具名比较。</p>
 *
 * <p>购买包本身按 <b>商品 id</b> 发送，不依赖下标，所以即使两端排序有差异也不会买错货。</p>
 */
public final class ShopCatalogManager {

    /** 同价时按道具 id 的 path 排序；path 相同（理论上不会）再用配方 id 兜底，保证稳定。 */
    private static final Comparator<RecipeHolder<ShopEntryRecipe>> ORDER = (a, b) -> {
        int byRarity = Integer.compare(LibRarities.orderOf(a.value().stack()), LibRarities.orderOf(b.value().stack()));
        if (byRarity != 0) {
            return byRarity;
        }
        int byPrice = Integer.compare(a.value().price(), b.value().price());
        if (byPrice != 0) {
            return byPrice;
        }
        int byItemId = itemPath(a).compareTo(itemPath(b));
        if (byItemId != 0) {
            return byItemId;
        }
        return a.id().compareTo(b.id());
    };

    /** 道具 id 去掉 modid 后的部分（注册名的 path）。 */
    private static String itemPath(RecipeHolder<ShopEntryRecipe> holder) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(holder.value().item());
        return key == null ? "" : key.getPath();
    }

    /** 客户端配方表来源；服务端永远是 {@code null}。 */
    private static volatile Supplier<RecipeManager> clientSource = () -> null;

    private ShopCatalogManager() {
    }

    /** 客户端专用：注册本端配方表来源，由客户端事件入口在类加载时调用。 */
    public static void registerClientSource(Supplier<RecipeManager> source) {
        clientSource = source;
    }

    /** 全部商品，已按 {@link #ORDER} 排序；还没进世界 / 数据未加载时返回空表。 */
    public static List<Entry> entries() {
        RecipeManager manager = recipeManager();
        if (manager == null) {
            return List.of();
        }
        List<Entry> entries = new ArrayList<>();
        for (RecipeHolder<ShopEntryRecipe> holder : sorted(manager)) {
            entries.add(toEntry(holder));
        }
        return List.copyOf(entries);
    }

    /** 按配方 id 查一条商品；查不到返回 {@code null}。 */
    @Nullable
    public static Entry byId(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        RecipeManager manager = recipeManager();
        if (manager == null) {
            return null;
        }
        for (RecipeHolder<ShopEntryRecipe> holder : sorted(manager)) {
            if (holder.id().equals(id)) {
                return toEntry(holder);
            }
        }
        return null;
    }

    private static Entry toEntry(RecipeHolder<ShopEntryRecipe> holder) {
        ShopEntryRecipe recipe = holder.value();
        return new Entry(holder.id(), recipe.stack(), recipe.currency(), recipe.price());
    }

    @Nullable
    private static RecipeManager recipeManager() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.getRecipeManager();
        }
        return clientSource.get();
    }

    private static List<RecipeHolder<ShopEntryRecipe>> sorted(RecipeManager manager) {
        List<RecipeHolder<ShopEntryRecipe>> recipes =
                new ArrayList<>(manager.getAllRecipesFor(LibContent.SHOP_ENTRY_TYPE.get()));
        recipes.sort(ORDER);
        return recipes;
    }

    /**
     * 一条商品的只读视图：配方 id、出货栈、货币物品与单价。
     * 调用方（购买页、JEI、服务端结算）只依赖这几个值。
     */
    public record Entry(ResourceLocation id, ItemStack stack, Item currency, int price) {
    }
}
