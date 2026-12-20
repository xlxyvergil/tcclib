package com.xlxyvergil.tcclib.mixin;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.xlxyvergil.tcclib.weapon.WeaponModAttributeHandler;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 客户端物品 tooltip 精确过滤：原版 {@code getTooltipLines} 为主手收集属性行时，
 * 只移除 UUID 属于 TCCLib 改装件生成的修饰符，其余模组/原版物品自身修饰符完整保留。
 *
 * <p>只影响 tooltip 的临时 Multimap，不改物品组件、不改事件输出、不影响实际属性计算；未安装改装件的物品直接走原方法。</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackWeaponModTooltipMixin {

    @Redirect(method = "getTooltipLines",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;getAttributeModifiers(Lnet/minecraft/world/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;"))
    private Multimap<Attribute, AttributeModifier> tcclib$hideOnlyWeaponModTooltipModifiers(ItemStack self, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> original = self.getAttributeModifiers(slot);
        if (slot != EquipmentSlot.MAINHAND || original.isEmpty() || !WeaponMods.hasModsKey(self)) {
            return original;
        }
        Set<UUID> ownUuids = WeaponModAttributeHandler.weaponModModifierUuids(self);
        if (ownUuids.isEmpty()) {
            return original;
        }
        boolean anyOwn = false;
        for (AttributeModifier modifier : original.values()) {
            if (ownUuids.contains(modifier.getId())) {
                anyOwn = true;
                break;
            }
        }
        if (!anyOwn) {
            return original;
        }
        Multimap<Attribute, AttributeModifier> shown = ArrayListMultimap.create();
        for (Map.Entry<Attribute, AttributeModifier> entry : original.entries()) {
            if (!ownUuids.contains(entry.getValue().getId())) {
                shown.put(entry.getKey(), entry.getValue());
            }
        }
        return shown;
    }
}
