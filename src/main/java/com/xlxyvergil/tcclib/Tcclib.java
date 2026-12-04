package com.xlxyvergil.tcclib;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.attribute.LibAttributes;
import com.xlxyvergil.tcclib.registry.LibRarities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

@Mod(Tcclib.MODID)
public class Tcclib {
    public static final String MODID = "tcclib";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Tcclib(IEventBus modEventBus) {
        // mod bus（IEventBus）：模组生命周期事件与 DeferredRegister 的注册挂载点。
        // game bus（NeoForge.EVENT_BUS）：游戏运行期事件；@SubscribeEvent 方法所在对象需先注册。
        LibAttributes.register(modEventBus);
        // 稀有度：本类初始化会强制触发 Rarity 枚举扩展取值并登记默认行文本，
        // 放在构造器里做，保证下游（tcc / xlvergilbaubles）注册物品时取到的不是 null。
        LibRarities.init();
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("{} server starting", MODID);
    }
}
