package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.client.modding.ClientPolarityTooltipComponent;
import com.xlxyvergil.tcclib.client.modding.ModdingPanelModule;
import com.xlxyvergil.tcclib.client.modding.PolarityTooltipComponent;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModules;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * TCCLib 通用卡槽框架的客户端接线（仅物理客户端）：
 * <ul>
 *   <li>向 {@link WeaponModPanelModules} 注册库内置的通用卡槽面板模块 {@link ModdingPanelModule}
 *       （认领 normal / special / arcane 三个角色槽组，负责槽位渲染、容量 HUD、催化按钮与极性弹层）；</li>
 *   <li>注册极性 tooltip 数据组件的客户端渲染工厂。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Tcclib.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibModdingClient {

    private LibModdingClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> WeaponModPanelModules.register(ModdingPanelModule.INSTANCE));
    }

    @SubscribeEvent
    public static void onRegisterTooltipFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(PolarityTooltipComponent.class, ClientPolarityTooltipComponent::new);
    }
}
