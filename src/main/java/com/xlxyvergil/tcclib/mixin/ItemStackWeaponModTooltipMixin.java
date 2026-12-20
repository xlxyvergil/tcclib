package com.xlxyvergil.tcclib.mixin;

import com.xlxyvergil.tcclib.weapon.WeaponModAttributeHandler;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;
import java.util.function.BiConsumer;

/**
 * 客户端物品 tooltip 精确过滤：原版 {@code addAttributeTooltips} 遍历修饰符时，
 * 只跳过 id 属于 TCCLib 改装件生成的修饰符，其余模组/原版物品自身修饰符完整保留。
 *
 * <p>过滤发生在原版 lambda 处理之前，因此全部都是我们自己的属性时不会留下空的“主手生效”标题；
 * 只影响 tooltip 展示，不改物品组件、不改实际属性计算；未安装改装件的物品直接走原方法。</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackWeaponModTooltipMixin {

    @Redirect(method = "addAttributeTooltips",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V"))
    private static void tcclib$hideOnlyWeaponModTooltipModifiers(ItemStack self, EquipmentSlotGroup slot,
                                                                  BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        if (!WeaponMods.hasModsKey(self)) {
            self.forEachModifier(slot, consumer);
            return;
        }
        Set<ResourceLocation> ownIds = WeaponModAttributeHandler.weaponModModifierIds(self);
        if (ownIds.isEmpty()) {
            self.forEachModifier(slot, consumer);
            return;
        }
        self.forEachModifier(slot, (attribute, modifier) -> {
            if (!ownIds.contains(modifier.id())) {
                consumer.accept(attribute, modifier);
            }
        });
    }
}
