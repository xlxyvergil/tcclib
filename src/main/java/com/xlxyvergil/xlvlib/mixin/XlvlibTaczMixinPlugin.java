package com.xlxyvergil.xlvlib.mixin;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Gates the optional TaCZ compatibility mixin config ({@code META-INF/xlvlib.tacz.mixins.json}).
 * The mod list is read through the early loader API, which is available before mod construction;
 * when TaCZ is absent every mixin in the config is skipped, so neither the mixin nor any TaCZ
 * class is loaded. This plugin itself deliberately references no TaCZ type.
 */
public final class XlvlibTaczMixinPlugin implements IMixinConfigPlugin {
    private boolean taczLoaded;

    @Override
    public void onLoad(String mixinPackage) {
        boolean present = false;
        try {
            LoadingModList loadingModList = FMLLoader.getLoadingModList();
            present = loadingModList != null && loadingModList.getModFileById("tacz") != null;
        } catch (Throwable ignored) {
            present = false;
        }
        this.taczLoaded = present;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return taczLoaded;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        // No cross-config target coordination is needed.
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // Nothing to do before the mixin is applied.
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // Nothing to do after the mixin is applied.
    }
}
