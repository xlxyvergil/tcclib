package com.xlxyvergil.xlvlib.workbench.loot;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xlxyvergil.xlvlib.fusion.FusionVesselItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.List;

/**
 * 战利品函数 {@code xlvlib:set_fusion_count}：把生成的融合容器（FusionVessel）的内融核心数量
 * 设为 [min, max] 区间内的随机值，供 {@link LootTableEventHandler} 在战利品池里挂载。
 *
 * <p>1.21.1 的战利品函数改用 {@link MapCodec} 序列化（旧版是 {@code Serializer} 内部类 +
 * Gson 手工读写）；json 里的字段名保持 {@code min} / {@code max} 不变，数据包无需改写。</p>
 */
public class SetFusionCountFunction extends LootItemConditionalFunction {

    public static final MapCodec<SetFusionCountFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            commonFields(instance).and(instance.group(
                    Codec.INT.fieldOf("min").forGetter(function -> function.minCount),
                    Codec.INT.fieldOf("max").forGetter(function -> function.maxCount)
            )).apply(instance, SetFusionCountFunction::new));

    private final int minCount;
    private final int maxCount;

    private SetFusionCountFunction(List<LootItemCondition> conditions, int minCount, int maxCount) {
        super(conditions);
        this.minCount = minCount;
        this.maxCount = maxCount;
    }

    @Override
    public ItemStack run(ItemStack stack, LootContext context) {
        int count;
        if (minCount >= maxCount) {
            count = minCount;
        } else {
            count = minCount + context.getRandom().nextInt(maxCount - minCount + 1);
        }
        FusionVesselItem.setFusionCount(stack, count);
        return stack;
    }

    @Override
    public LootItemFunctionType<SetFusionCountFunction> getType() {
        return LibContent.SET_FUSION_COUNT.get();
    }

    // -- 构造器 --

    public static Builder builder(int minCount, int maxCount) {
        return new Builder(minCount, maxCount);
    }

    public static class Builder extends LootItemConditionalFunction.Builder<SetFusionCountFunction.Builder> {
        private final int minCount;
        private final int maxCount;

        public Builder(int minCount, int maxCount) {
            this.minCount = minCount;
            this.maxCount = maxCount;
        }

        @Override
        protected Builder getThis() {
            return this;
        }

        @Override
        public LootItemFunction build() {
            return new SetFusionCountFunction(getConditions(), minCount, maxCount);
        }
    }
}