package com.xlxyvergil.tcclib.client.fx;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.List;
import java.util.Optional;

/**
 * 把 {@code ldlib2/} 目录以 tcc 命名空间注册成内置资源包，并在客户端启动时生成默认 .fx。
 *
 * <h3>为什么需要它</h3>
 * <p>我们的 .fx 放在 {@code ldlib2/assets/tcclib/fx/}。LDLib2 自己注入的
 * {@code CustomResourcePack}（根 {@code gameDir/ldlib2}）虽然会扫 assets 下全部命名空间，
 * 但那是 mixin 在每次 reload 时追加的兜底；这里再用 {@link AddPackFindersEvent} 显式注册一个
 * {@code Pack.Position.TOP} + {@code required=true} 的包，保证 {@code FXHelper.getFX(tcc:...)}
 * 始终读得到、且优先级最高（玩家仍可用外部资源包覆盖）。两者指向同一目录，内容一致，不冲突。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code Pack.create(...)} 静态工厂已移除，改为
 * {@code new Pack(PackLocationInfo, Pack.ResourcesSupplier, Pack.Metadata, PackSelectionConfig)}；
 * {@code Pack.Info} → {@code Pack.Metadata}；{@code PathPackResources} 构造器改收
 * {@link PackLocationInfo}，这里直接用现成的 {@link PathPackResources.PathResourcesSupplier}。
 * {@code AddPackFindersEvent} 在 {@code net.neoforged.neoforge.event}（MOD 总线）；
 * {@code @Mod.EventBusSubscriber} 换成 {@code @EventBusSubscriber}。</p>
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibFxPack {

    private static final String PACK_ID = "tcc_fx";

    private LibFxPack() {
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addRepositorySource(consumer -> {
            // 包根 = gameDir/ldlib2（assets 目录的父级），PathPackResources 按 assets/<ns>/ 解析
            var dir = LDLib2.getAssetsDir().getParentFile().toPath();
            var location = new PackLocationInfo(PACK_ID, Component.literal("TCCLib FX"),
                    PackSource.BUILT_IN, Optional.empty());
            var metadata = new Pack.Metadata(
                    Component.literal("工作台 Photon 特效资源（ldlib2/assets/tcclib）"),
                    PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), true);
            Pack pack = new Pack(location, new PathPackResources.PathResourcesSupplier(dir),
                    metadata, new PackSelectionConfig(true, Pack.Position.TOP, true));
            consumer.accept(pack);
        });
    }

    /** 首启生成默认 .fx / .fxproj（_tcclib_gen 版本戳控制重写，玩家改过的不覆盖）。 */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> LibFxAssets.ensureAll(LDLib2.getAssetsDir()));
    }
}