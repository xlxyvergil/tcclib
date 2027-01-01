package com.xlxyvergil.xlvlib.weapon.api;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Identity contract for one ordinary weapon-mod definition and its host slot group. */
public record WeaponModIdentity(ResourceLocation definitionId, ResourceLocation slotGroupId) {
    public WeaponModIdentity {
        Objects.requireNonNull(definitionId, "definitionId");
        Objects.requireNonNull(slotGroupId, "slotGroupId");
        if (!definitionId.getNamespace().equals(slotGroupId.getNamespace())) {
            throw new IllegalArgumentException("Definition and slot group namespaces must match");
        }
    }

    /** The slot group's owner registers the item with this exact ID. */
    public ResourceLocation hostItemId() {
        return slotGroupId;
    }
}
