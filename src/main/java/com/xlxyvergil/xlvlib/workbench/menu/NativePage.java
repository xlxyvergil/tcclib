package com.xlxyvergil.xlvlib.workbench.menu;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;

/** Frozen page-local shape. Ordinals describe persistence, never display order or menu indices. */
public record NativePage(ResourceLocation id, String translationKey, int button,
                         List<SlotSpec> slots, NativeHostAdapter adapter) {
    public record SlotSpec(int ordinal, ResourceLocation group, int index,
                           boolean polarizable, String translationKey) {}

    public NativePage {
        Objects.requireNonNull(id);
        Objects.requireNonNull(translationKey);
        slots = List.copyOf(slots);
        Objects.requireNonNull(adapter);
    }
}
