package com.xlxyvergil.xlvlib.client.jei;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 裂罅碎银在 JEI 里的整页展示，形式参考 AdvancedLootInfo 的战利品表页面：
 * 一次使用可能获得的全部改装件放在同一页的随机池里，每项在悬停提示中给出概率与数量。
 *
 * <p>概率来自服务端下发快照里的权重：{@code weight / totalWeight}，与
 * {@code RiftSilverEntries#draw} 的实际抽取口径一致。</p>
 *
 * @param input   输入：裂罅碎银本体（悬停/合成展示用，同时作为隐形输入参与 JEI 检索）
 * @param entries 该页列出的全部可能产出
 */
public record RiftSilverPageRecipe(ItemStack input, List<Entry> entries) {
    public RiftSilverPageRecipe {
        input = input == null ? ItemStack.EMPTY : input.copy();
        entries = List.copyOf(entries == null ? List.of() : entries);
    }

    /**
     * 一条可能获得的改装件。
     *
     * @param output      产物：带变体数据的改装件栈
     * @param weight      该条目在有效池中的权重
     * @param totalWeight 有效池的总权重
     */
    public record Entry(ItemStack output, int weight, int totalWeight) {
        public Entry {
            output = output == null ? ItemStack.EMPTY : output.copy();
            if (weight <= 0) {
                throw new IllegalArgumentException("weight must be positive: " + weight);
            }
            if (totalWeight < weight) {
                throw new IllegalArgumentException("totalWeight must be >= weight");
            }
        }

        /** 一次使用抽到该产物的概率，区间 (0, 1]。 */
        public double chance() {
            return (double) weight / (double) totalWeight;
        }
    }
}
