package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import javax.annotation.Nullable;

/** Lib-owned instance polarity; never applies to ordinary cards. */
public final class RivenPolarity {
    public static final String KEY = "xlvlib_riven_polarity";
    private static final ModdingPolarity[] REGULAR = {
            ModdingPolarity.MADURAI, ModdingPolarity.VAZARIN, ModdingPolarity.NARAMON,
            ModdingPolarity.ZENURIK, ModdingPolarity.UNAIRU
    };

    private RivenPolarity() {}

    @Nullable
    public static ModdingPolarity read(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ItemNbtHelper.hasTag(stack)) return null;
        ModdingPolarity value = ModdingPolarity.byId(ItemNbtHelper.getTag(stack).getString(KEY));
        return indexOf(value) < 0 ? null : value;
    }

    public static void write(ItemStack stack, ModdingPolarity polarity) {
        if (indexOf(polarity) < 0) throw new IllegalArgumentException("not a regular riven polarity");
        ItemNbtHelper.updateTag(stack, tag -> tag.putString(KEY, polarity.id()));
    }

    public static ModdingPolarity initial(RandomSource random) {
        return REGULAR[random.nextInt(REGULAR.length)];
    }

    public static ModdingPolarity reroll(ModdingPolarity current, RandomSource random) {
        int excluded = indexOf(current);
        if (excluded < 0) throw new IllegalArgumentException("invalid current riven polarity");
        int index = random.nextInt(REGULAR.length - 1);
        return REGULAR[index >= excluded ? index + 1 : index];
    }

    private static int indexOf(@Nullable ModdingPolarity polarity) {
        for (int i = 0; i < REGULAR.length; i++) if (REGULAR[i] == polarity) return i;
        return -1;
    }
}
