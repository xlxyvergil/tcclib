package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.client.workbench.RivenWorkbenchScreen;
import com.xlxyvergil.xlvlib.client.workbench.SpinningCoreRenderer;
import com.xlxyvergil.xlvlib.client.workbench.TeshinShopScreen;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.workbench.RivenWorkbenchBlockEntity;
import com.xlxyvergil.xlvlib.workbench.WorkbenchCoreBlockEntity;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * XLVLib 工作台客户端接线：公共菜单界面绑定、工作台核心渲染器、客户端配方表来源（仅客户端）。
 */
@Mod.EventBusSubscriber(modid = Xlvlib.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibWorkbenchClient {

    private LibWorkbenchClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(LibContent.RIVEN_WORKBENCH_MENU.get(), RivenWorkbenchScreen::new);
            MenuScreens.register(LibContent.TESHIN_SHOP.get(), TeshinShopScreen::new);
            LibContent.registerClientRecipeSources(LibWorkbenchClient::recipes);
        });
    }

    private static net.minecraft.world.item.crafting.RecipeManager recipes() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        return connection == null ? null : connection.getRecipeManager();
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LibContent.RIVEN_WORKBENCH_BE.get(),
                context -> new SpinningCoreRenderer<RivenWorkbenchBlockEntity>(
                        context, SpinningCoreRenderer.RIVEN_CORE, -1.0F));
        event.registerBlockEntityRenderer(LibContent.TESHIN_WORKBENCH_BE.get(),
                context -> new SpinningCoreRenderer<WorkbenchCoreBlockEntity>(
                        context, SpinningCoreRenderer.TESHIN_CORE, 1.0F));
    }
}
