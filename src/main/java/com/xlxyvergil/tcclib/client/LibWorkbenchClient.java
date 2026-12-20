package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.client.workbench.RivenWorkbenchScreen;
import com.xlxyvergil.tcclib.client.workbench.SpinningCoreRenderer;
import com.xlxyvergil.tcclib.client.workbench.TeshinShopScreen;
import com.xlxyvergil.tcclib.registry.LibContent;
import com.xlxyvergil.tcclib.workbench.RivenWorkbenchBlockEntity;
import com.xlxyvergil.tcclib.workbench.WorkbenchCoreBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import javax.annotation.Nullable;

/**
 * TCCLib 工作台客户端接线：公共菜单界面绑定、工作台核心渲染器、客户端配方表来源（仅客户端）。
 *
 * <p>1.21.1：菜单界面只能经 {@link RegisterMenuScreensEvent} 注册（{@code MenuScreens.register} 为包私有）；
 * 客户端配方表从当前 {@link ClientLevel#getRecipeManager()} 取。</p>
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibWorkbenchClient {

    private LibWorkbenchClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            LibContent.registerClientRecipeSources(LibWorkbenchClient::recipes);
        });
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(LibContent.RIVEN_WORKBENCH_MENU.get(), RivenWorkbenchScreen::new);
        event.register(LibContent.TESHIN_SHOP.get(), TeshinShopScreen::new);
    }

    @Nullable
    private static RecipeManager recipes() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : level.getRecipeManager();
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
