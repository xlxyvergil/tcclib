package com.xlxyvergil.xlvlib.recipe;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 泰辛商店「购买」页的一条商品：数据包 {@code data/xlvlib/recipe/shop/*.json}。
 *
 * <p>它复用原版 {@code RecipeManager}：配方会随原版配方同步下发到客户端，
 * 所以服务端结算与客户端界面读的是同一份数据，不存在「显示能买、点下去被拒」。
 * 商品与价格都不再硬编码在 Java 里，数据包作者可以自由增删。</p>
 *
 * <p>出货栈在 {@link #stack()} 里<b>现造</b>而不是加载时造好：变体定义（
 * {@code data/<ns>/weapon_mods/*.json}）由 xlvlib 的数据包重载器加载，
 * 与配方重载的先后顺序不保证；加载期提前造栈可能拿到空栈（紫黑格）。</p>
 *
 * <p>目录顺序由 {@code ShopCatalogManager} 统一决定：<b>价格升序，同价按道具 id
 * （注册名的 path，即 modid 之后那段）字典序</b>，所以数据包里不需要也不存在手写的排序号。</p>
 *
 * <p>出货栈在 {@link #stack()} 里<b>现造</b>而不是加载时造好：变体定义（
 * {@code data/<ns>/weapon_mods/*.json}）由 xlvlib 的数据包重载器加载，
 * 与配方重载的先后顺序不保证；加载期提前造栈可能拿到空栈（紫黑格）。</p>
 *
 * <p>1.21.1 的配方不再自带 id（由 {@code RecipeHolder} 提供），商品 id 从 holder 取。</p>
 */
public class ShopEntryRecipe implements Recipe<SingleRecipeInput> {

    private final Item item;
    @Nullable
    private final String variantId;
    private final Item currency;
    private final int price;
    private final ResourceLocation shopId;

    public ShopEntryRecipe(Item item, @Nullable String variantId, Item currency, int price,
                           ResourceLocation shopId) {
        this.item = item;
        this.variantId = variantId;
        this.currency = currency;
        this.price = price;
        this.shopId = Objects.requireNonNull(shopId, "shopId");
    }

    public Item item() {
        return this.item;
    }

    @Nullable
    public String variantId() {
        return this.variantId;
    }

    public Item currency() {
        return this.currency;
    }

    public int price() {
        return this.price;
    }

    public ResourceLocation shopId() {
        return this.shopId;
    }

    /**
     * 出货栈（数量 1）。变体商品用 {@link ItemVariantStacks#of} 带 NBT；变体定义缺失时退回宿主本体，
     * 保证界面与出货流程都不会拿到空气。
     */
    public ItemStack stack() {
        if (this.variantId == null) {
            return new ItemStack(this.item);
        }
        ResourceLocation itemKey = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this.item);
        ResourceLocation variant = this.variantId.indexOf(':') >= 0
                ? ResourceLocation.tryParse(this.variantId)
                : (itemKey == null ? null : ResourceLocation.fromNamespaceAndPath(itemKey.getNamespace(), this.variantId));
        ItemStack stack = variant == null ? ItemStack.EMPTY : ItemVariantStacks.of(this.item, variant);
        return stack.isEmpty() ? new ItemStack(this.item) : stack;
    }

    /** 不参与合成：商品表只是借配方系统做数据包与同步。 */
    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider provider) {
        return this.stack();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider provider) {
        return this.stack();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LibContent.SHOP_ENTRY.get();
    }

    @Override
    public RecipeType<?> getType() {
        return LibContent.SHOP_ENTRY_TYPE.get();
    }

    /** 不进配方书。 */
    @Override
    public boolean isSpecial() {
        return true;
    }
}
