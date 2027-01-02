package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.recipe.FusionVesselCombineRecipe;
import com.xlxyvergil.xlvlib.client.ItemVariantSubtypeInterpreter;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * XLVLib 自己的 JEI 插件。
 *
 * <p>注册 XLVLib 的七类展示：赤毒转换、融合容器合并、裂罅揭示、裂罅碎银产出，
 * 以及泰辛工作台的商店购买 / 可出售 / 可强化。
 * 崩坏结晶合成与饰品进化路径不由本模组注册。</p>
 *
 * <p>融合升级曾经也是这里的一个类别（合成台 + 融合容器），现在升级改由泰辛工作台的「强化」页完成，
 * 合成台的 {@code fusion_upgrade} 配方已整条移除，所以这里不再注册它。</p>
 *
 * <p>融合容器合并是 {@link net.minecraft.world.item.crafting.CustomRecipe}：
 * 输入组合由物品 NBT 与槽位内容动态决定，数据包里只有一条「类型声明」配方，无法穷举成具体配方。
 * 因此这里把数据包加载出来的那一条真实配方实例交给 JEI，类别内部再用真实物品/NBT 摆出示例槽位。</p>
 *
 * <p>泰辛工作台的三个页签与裂罅揭示的条目同样不从 {@code RecipeManager} 取，
 * 而是由 {@link TeshinJeiRecipes} 按商店目录、变体定义与 {@code 有效裂罅类型} 本地推导（购买读静态目录，
 * 可出售 / 可强化按变体栈现算判定，揭示按类型 × 变体拼出），所以不需要数据包里有对应配方类型。</p>
 */
@JeiPlugin
public final class LibJeiPlugin implements IModPlugin {

    /**
     * JEI 插件 UID，必须全局唯一。
     */
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "jei");
    }

    /**
     * 给 58 个宿主物品挂上共用库的变体解释器。
     *
     * <p><b>为什么必须注册：</b>JEI 的物品列表按 uid 去重，而 uid 默认只由「物品 + 子类型」组成
     * （{@code StackHelper.getUidForStack}）；不注册解释器时子类型恒空，58 个宿主的 88 个变体栈
     * 会被折叠成 58 条，且同一变体换了附魔又会被当成另一条。共用库的
     * {@link ItemVariantSubtypeInterpreter} 把子类型收敛成变体 id，无变体 NBT 的栈统一返回
     * {@code NONE}（与基础变体共条）。</p>
     *
     * <p>裂罅比较特殊：{@code xlvlib:riven} 没有同名基础变体，8 份定义全是类型变体，
     * 它的子类型键就是 {@code xlvlib:<pack>/<type>} 一类的变体 id，解释器照样适用。</p>
     */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        for (DeferredHolder<Item, Item> host : LibContent.ordered()) {
            ItemVariantSubtypeInterpreter.register(registration, host.get());
        }
    }

    /**
     * 注册七个类别；GUI 辅助器由 JEI 注入，类别的图标/箭头都从它创建。
     */
    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new KuvaConversionRecipeCategory(guiHelper),
                new FusionVesselCombineRecipeCategory(guiHelper),
                new RivenRevealRecipeCategory(guiHelper),
                new RiftSilverRecipeCategory(guiHelper),
                new ShopPurchaseRecipeCategory(guiHelper),
                new ShopSellableRecipeCategory(guiHelper),
                new ShopUpgradeableRecipeCategory(guiHelper));
    }

    /**
     * 前两类从服务端同步下来的配方管理器里取真实配方实例；裂罅揭示与泰辛工作台的三个页签本地推导。
     * 统一受「世界尚未建立」保护：JEI 只在进入世界后加载配方，那时才有配方管理器与已同步的数据包。
     */
    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        RecipeManager recipeManager = level.getRecipeManager();

        // 赤毒转换：独立的 RecipeType，直接取全部。
        // 1.21.1 的 getAllRecipesFor 返回 RecipeHolder 列表，JEI 只接受配方实例本身。
        registration.addRecipes(KuvaConversionRecipeCategory.TYPE,
                recipeManager.getAllRecipesFor(LibContent.KUVA_CONVERSION_TYPE.get()).stream()
                        .map(net.minecraft.world.item.crafting.RecipeHolder::value)
                        .toList());

        // 融合容器合并：CustomRecipe 走合成配方类型，需按实例类型过滤。
        registration.addRecipes(FusionVesselCombineRecipeCategory.TYPE, vesselCombines(recipeManager));

        // ---- 泰辛工作台三个页签：条目本地生成，不读 RecipeManager。
        // 仍留在这个方法里（受上面的 level != null 保护）：JEI 只在进入世界后才加载配方，
        // 那时数据包（变体定义）一定已同步，可出售 / 可强化才拿得到变体栈。
        registration.addRecipes(ShopPurchaseRecipeCategory.TYPE, TeshinJeiRecipes.purchases());
        registration.addRecipes(ShopSellableRecipeCategory.TYPE, TeshinJeiRecipes.sellables());
        registration.addRecipes(ShopUpgradeableRecipeCategory.TYPE, TeshinJeiRecipes.upgradeables());

        // ---- 裂罅揭示：同样本地生成（有效裂罅类型 × 变体定义），不读 RecipeManager。
        // 放在 level != null 之后是必需的：产物栈要靠已同步的变体定义才带得上数据组件。
        registration.addRecipes(RivenRevealRecipeCategory.TYPE, TeshinJeiRecipes.rivenReveals());

        // ---- 裂罅碎银产出：由服务端下发的有效条目快照按权重换算概率，不读 RecipeManager。
        registration.addRecipes(RiftSilverRecipeCategory.TYPE, RiftSilverJeiRecipes.recipes());
    }

    /**
     * 催化剂：赤毒转换与裂罅揭示都在裂罅工作台做，融合容器合并在合成台做，泰辛工作台的三个页签挂泰辛工作台本体。
     *
     * <p>同一个物品挂多个类别是 JEI 允许的：在工作台上按 U/R 会一次列出它参与的全部类别。</p>
     */
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(LibContent.RIVEN_WORKBENCH_ITEM.get()),
                KuvaConversionRecipeCategory.TYPE,
                RivenRevealRecipeCategory.TYPE);
        registration.addRecipeCatalyst(new ItemStack(Items.CRAFTING_TABLE),
                FusionVesselCombineRecipeCategory.TYPE);
        ItemStack teshinWorkbench = new ItemStack(LibContent.TESHIN_WORKBENCH_ITEM.get());
        registration.addRecipeCatalyst(teshinWorkbench.copy(), ShopPurchaseRecipeCategory.TYPE);
        registration.addRecipeCatalyst(teshinWorkbench.copy(), ShopSellableRecipeCategory.TYPE);
        registration.addRecipeCatalyst(teshinWorkbench.copy(), ShopUpgradeableRecipeCategory.TYPE);
        registration.addRecipeCatalyst(new ItemStack(LibContent.RIFT_SILVER.get()),
                RiftSilverRecipeCategory.TYPE);
    }

    /**
     * 从合成配方里筛出融合容器合并实例（数据包 data/xlvlib/recipe/fusion_vessel_combine.json）。
     */
    private static List<FusionVesselCombineRecipe> vesselCombines(RecipeManager recipeManager) {
        List<FusionVesselCombineRecipe> recipes = new ArrayList<>();
        for (net.minecraft.world.item.crafting.RecipeHolder<CraftingRecipe> holder
                : recipeManager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (holder.value() instanceof FusionVesselCombineRecipe combine) {
                recipes.add(combine);
            }
        }
        return recipes;
    }
}
