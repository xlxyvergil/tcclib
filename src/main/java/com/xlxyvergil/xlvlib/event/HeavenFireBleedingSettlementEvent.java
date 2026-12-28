package com.xlxyvergil.xlvlib.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

/**
 * 天火流血过期结算事件。
 *
 * <p>从旧工程 {@code com.xlxyvergil.xlcc.event.HeavenFireBleedingSettlementEvent} 平移，
 * 包名改到 {@code com.xlxyvergil.xlvlib.event}；字段、构造器、getter 语义保持不变，
 * 以便下游按同一套逻辑消费。</p>
 *
 * <p>触发点：{@link HeavenFireBleedingHandler} 在 {@code MobEffectEvent.Expired}
 * 命中天火流血时投递。</p>
 */
public class HeavenFireBleedingSettlementEvent extends Event {

    private final LivingEntity entity;
    private final boolean dead;

    public HeavenFireBleedingSettlementEvent(LivingEntity entity, boolean dead) {
        this.entity = entity;
        this.dead = dead;
    }

    /** 流血结束（或死亡）的实体。 */
    public LivingEntity getEntity() {
        return entity;
    }

    /** 触发这次结算时实体是否已死亡。 */
    public boolean isDead() {
        return dead;
    }
}
