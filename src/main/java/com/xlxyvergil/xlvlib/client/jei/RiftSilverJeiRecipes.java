package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * 裂罅碎银的 JEI 条目生成器：从服务端下发的有效条目快照重建产物栈与概率。
 *
 * <p>只在客户端（{@code LibJeiPlugin#registerRecipes}）调用；快照尚未到达时返回空表，
 * 类别暂时为空即可，不抛异常。整页只生成一条配方（与 AdvancedLootInfo 的「一张战利品表
 * 一页」一致），所有可能产出放在同一页里；产物栈一律走 {@link ItemVariantStacks#of}，
 * 保证带变体数据、能被 JEI 检索到。</p>
 */
public final class RiftSilverJeiRecipes {

    private RiftSilverJeiRecipes() {
    }

    /** 全部有效条目的单页配方；没有有效条目时返回空表。 */
    public static List<RiftSilverPageRecipe> recipes() {
        List<RiftSilverSynced.Entry> entries = RiftSilverSynced.entries();
        int totalWeight = RiftSilverSynced.totalWeight();
        if (entries.isEmpty() || totalWeight <= 0) {
            return List.of();
        }
        List<RiftSilverPageRecipe.Entry> valid = new ArrayList<>(entries.size());
        for (RiftSilverSynced.Entry entry : entries) {
            try {
                Item item = ForgeRegistries.ITEMS.getValue(entry.item());
                if (!(item instanceof WeaponModItem mod)) {
                    continue;
                }
                ItemStack output = ItemVariantStacks.of(item, entry.variant());
                if (output.isEmpty() || mod.profileOf(output) == null) {
                    continue;
                }
                valid.add(new RiftSilverPageRecipe.Entry(output, entry.weight(), totalWeight));
            } catch (RuntimeException ignored) {
                // 单条异常不影响其他条目；快照本身已由服务端校验过。
            }
        }
        if (valid.isEmpty()) {
            return List.of();
        }
        return List.of(new RiftSilverPageRecipe(new ItemStack(LibContent.RIFT_SILVER.get()), valid));
    }
}
