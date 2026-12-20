package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.riven.RivenAffix;
import com.xlxyvergil.tcclib.riven.RivenAffixDef;
import com.xlxyvergil.tcclib.riven.RivenData;
import com.xlxyvergil.tcclib.riven.RivenHosts;
import com.xlxyvergil.tcclib.riven.RivenLayout;
import com.xlxyvergil.tcclib.riven.RivenType;
import com.xlxyvergil.tcclib.weapon.WeaponModNbt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** TCCLib 基础父卡的创造页样品：写入合法词条数据，保证基础卡可被改装页安装。仅用原版属性。 */
final class LibRivenSamples {

    private static final List<RivenAffix> BASE_AFFIXES = List.of(
            new RivenAffix("max_health", "minecraft:max_health", 0.05D, true, RivenAffixDef.COMPUTE_MULTIPLY_BASE),
            new RivenAffix("armor", "minecraft:armor", 0.05D, true, RivenAffixDef.COMPUTE_MULTIPLY_BASE));

    private LibRivenSamples() {
    }

    static ItemStack fill(ItemStack stack) {
        ResourceLocation variantId = WeaponModNbt.readVariantId(stack);
        RivenType type = RivenData.typeOfVariant(variantId);
        if (type == null) {
            return stack;
        }
        ResourceLocation poolId = ResourceLocation.fromNamespaceAndPath(RivenHosts.namespace(), type.id());
        new RivenData(type, poolId, RivenLayout.of(BASE_AFFIXES.size(), -1), BASE_AFFIXES, 0, 0).write(stack);
        return stack;
    }
}
