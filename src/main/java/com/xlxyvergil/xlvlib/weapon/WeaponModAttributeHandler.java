package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * 属性改装件的原生 Forge 物品属性输出：在主手 {@code ItemAttributeModifierEvent} 中把武器
 * {@code xlvlib_mods} 里各安装项的修饰符追加到物品上（仅 {@code addModifier}，不改默认属性、
 * 不写实体属性、不读世界、无共享可变缓存）。
 *
 * <p>UUID 由逻辑键 {@code xlvlib:mod/<slot>/<variantId>/<key>} 派生（确定性 v3），与数值无关；
 * 修饰符名 {@code xlvlib.mod.<slot>.<variantId>.<key>}。</p>
 */
public final class WeaponModAttributeHandler {

    private WeaponModAttributeHandler() {
    }

    @SubscribeEvent
    public static void onItemAttributes(ItemAttributeModifierEvent event) {
        ItemStack weapon = event.getItemStack();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        ModifierContext ctx = new ModifierContext(installed);
        for (InstalledWeaponMod inst : installed) {
            if (!(inst.stack().getItem() instanceof WeaponModItem item)) {
                continue;
            }
            ItemVariantDefinition def = WeaponModItem.definitionOf(inst.stack());
            WeaponModProfile profile = item.profileOf(inst.stack());
            if (profile == null || (def == null && !(item instanceof com.xlxyvergil.xlvlib.riven.RivenItem))) {
                continue;
            }
            final String group = inst.group().toString();
            final int index = inst.index();
            final String variantId = profile.variantId();
            com.xlxyvergil.xlvlib.weapon.api.ModifierSink sink = (attr, op, amount, key) -> {
                if (attr == null || op == null || key == null || key.isEmpty() || !Double.isFinite(amount)) {
                    return;
                }
                String logicalKey = "xlvlib:mod/" + group + "/" + index + "/" + variantId + "/" + key;
                UUID uuid = UUID.nameUUIDFromBytes(logicalKey.getBytes(StandardCharsets.UTF_8));
                // 1.21.1：AttributeModifier 是 (ResourceLocation id, amount, operation) 记录；id 用确定性 UUID 的字符串保证合法
                ResourceLocation modifierId = ResourceLocation.fromNamespaceAndPath("xlvlib", uuid.toString());
                event.addModifier(attr, new AttributeModifier(modifierId, amount, op), EquipmentSlotGroup.MAINHAND);
            };
            if (item instanceof com.xlxyvergil.xlvlib.riven.RivenItem riven) {
                riven.collectRivenModifiers(inst.stack(), sink);
            } else {
                item.collectModifiersFor(inst.stack(), def, profile, ctx, sink);
            }
        }
    }
}
