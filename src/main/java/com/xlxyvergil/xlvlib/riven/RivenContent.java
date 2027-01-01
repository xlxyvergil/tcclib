package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.registry.LibContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import javax.annotation.Nullable;
import java.util.function.Supplier;

/** The Lib-owned unidentified item is the only reveal input. */
public final class RivenContent {
    private RivenContent() {}

    /** Retained solely for Lib's initialization call; no external provider can replace the item. */
    public static void registerUnidentified(@Nullable ResourceLocation id, int priority,
                                            @Nullable Supplier<? extends Item> supplier) {
        if (id == null || !id.toString().equals("xlvlib:riven_unidentified") || priority != 0
                || supplier != LibContent.RIVEN_UNIDENTIFIED) {
            throw new IllegalArgumentException("unidentified riven is owned by xlvlib");
        }
    }

    public static Item unidentifiedItem() {
        return LibContent.RIVEN_UNIDENTIFIED.get();
    }

    public static boolean isUnidentified(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(LibContent.RIVEN_UNIDENTIFIED.get());
    }
}
