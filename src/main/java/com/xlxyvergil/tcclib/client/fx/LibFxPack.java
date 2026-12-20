package com.xlxyvergil.tcclib.client.fx;

import com.lowdragmc.lowdraglib.LDLib;
import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 把 {@code ldlib/} 目录以 tcclib 命名空间注册成内置资源包，并在客户端启动时生成默认 .fx。
 *
 * <h3>为什么需要它</h3>
 * <p>LDLib 自己注入的 {@code CustomResourcePack} 只服务 {@code ldlib} 命名空间
 * （MultiPackResourceManager 按 getNamespaces() 分桶，对非本包命名空间直接返回 null）。
 * 我们的 .fx 放在 {@code ldlib/assets/tcclib/fx/}，不注册这个包的话
 * {@code FXHelper.getFX(tcclib:...)} 永远读不到（xlvb 已验证的坑，照搬其解法）。</p>
 *
 * <p>TOP + required=true：始终启用；玩家仍可用外部资源包覆盖。
 * ldlib 目录没有 pack.mcmeta，所以用 {@link Pack#create} 显式给 Info。</p>
 */
@Mod.EventBusSubscriber(modid = Tcclib.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibFxPack {

    private static final String PACK_ID = "tcclib_fx";

    private LibFxPack() {
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addRepositorySource(consumer -> {
            var dir = LDLib.getLDLibDir().toPath();
            Pack pack = Pack.create(
                    PACK_ID,
                    Component.literal("TCCLib FX"),
                    true, // required：始终启用，不出现在可关闭列表
                    id -> new PathPackResources(id, dir, false),
                    new Pack.Info(Component.literal("工作台 Photon 特效资源（ldlib/assets/tcclib）"),
                            SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES),
                            FeatureFlags.VANILLA_SET),
                    PackType.CLIENT_RESOURCES,
                    Pack.Position.TOP,
                    false,
                    PackSource.BUILT_IN);
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }

    /** 首启生成默认 .fx / .fxproj（_tcclib_gen 版本戳控制重写，玩家改过的不覆盖）。 */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> LibFxAssets.ensureAll(LDLib.getLDLibDir()));
    }
}
