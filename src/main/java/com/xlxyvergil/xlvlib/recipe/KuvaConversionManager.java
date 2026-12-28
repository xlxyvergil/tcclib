package com.xlxyvergil.xlvlib.recipe;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.recipe.KuvaConversionRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 赤毒转换表的只读视图。
 *
 * <p>转换表已经是真正的 {@link KuvaConversionRecipe}，数据由原版 {@link RecipeManager} 从
 * {@code data/xlcc/recipes/kuva_conversion/*.json} 读取并随原版配方同步到客户端，
 * 所以这里不再自己监听数据包重载，只负责按物品查找。
 *
 * <p>服务端取 {@link MinecraftServer#getRecipeManager()}；客户端没有服务端实例，由客户端入口
 * （{@code client.XlccClientRecipeSetup} 注册 {@code client.ClientRecipeSource}）提供自己的配方表来源，
 * 避免在公共代码里直接引用客户端类。还没进入世界 / 还没注册来源时 {@code find} 返回 {@code null}（不崩）。
 */
public final class KuvaConversionManager {

    /** 按配方 id 排序，保证“第一个匹配”在两次查询之间稳定（与原加载器的行为一致）。 */
    private static final Comparator<net.minecraft.world.item.crafting.RecipeHolder<KuvaConversionRecipe>> BY_ID =
            Comparator.comparing(holder -> holder.id());

    /** 客户端配方表来源；服务端永远是 {@code null}。 */
    private static volatile Supplier<RecipeManager> clientSource = () -> null;

    private KuvaConversionManager() {
    }

    /** 客户端专用：注册本端配方表来源，由客户端事件入口在类加载时调用。 */
    public static void registerClientSource(Supplier<RecipeManager> source) {
        clientSource = source;
    }

    @Nullable
    public static Conversion find(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        RecipeManager manager = recipeManager();
        if (manager == null) {
            return null;
        }
        return find(manager, stack);
    }

    /** 在指定的配方表里查找第一个匹配的转换。 */
    @Nullable
    public static Conversion find(RecipeManager manager, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (net.minecraft.world.item.crafting.RecipeHolder<KuvaConversionRecipe> holder : sorted(manager)) {
            KuvaConversionRecipe recipe = holder.value();
            if (recipe.matches(stack)) {
                return new Conversion(holder.id(), recipe.ingredient(), recipe.kuva(), recipe.time());
            }
        }
        return null;
    }

    /** 全部转换，按配方 id 排序。 */
    public static Map<ResourceLocation, Conversion> all() {
        RecipeManager manager = recipeManager();
        if (manager == null) {
            return Map.of();
        }
        Map<ResourceLocation, Conversion> conversions = new LinkedHashMap<>();
        for (net.minecraft.world.item.crafting.RecipeHolder<KuvaConversionRecipe> holder : sorted(manager)) {
            KuvaConversionRecipe recipe = holder.value();
            conversions.put(holder.id(),
                    new Conversion(holder.id(), recipe.ingredient(), recipe.kuva(), recipe.time()));
        }
        return conversions;
    }

    @Nullable
    private static RecipeManager recipeManager() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.getRecipeManager();
        }
        return clientSource.get();
    }

    private static List<net.minecraft.world.item.crafting.RecipeHolder<KuvaConversionRecipe>> sorted(RecipeManager manager) {
        List<net.minecraft.world.item.crafting.RecipeHolder<KuvaConversionRecipe>> recipes =
                new ArrayList<>(manager.getAllRecipesFor(LibContent.KUVA_CONVERSION_TYPE.get()));
        recipes.sort(BY_ID);
        return recipes;
    }

    /**
     * 单格转换视图：配方 id、材料（已展开的物品 / 标签）、赤毒数量与周期 tick 数。
     * 调用方（工作台方块实体、菜单）只依赖这四个值，换成配方对象后签名保持不变。
     */
    public record Conversion(ResourceLocation id, Ingredient ingredient, int kuva, int time) {

        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && this.ingredient.test(stack);
        }
    }
}
