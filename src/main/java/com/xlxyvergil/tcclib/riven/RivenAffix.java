package com.xlxyvergil.tcclib.riven;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 固化到物品 NBT 的一条裂罅词条。value 是带方向的最终值，beneficial 表示绿条还是红条。 */
public record RivenAffix(String id, String attr, double value, boolean beneficial, String compute) {

    public RivenAffix {
        compute = RivenAffixDef.normalizeCompute(compute);
    }

    /** 由 compute 推导属性操作。 */
    public AttributeModifier.Operation operation() {
        return RivenAffixDef.operationFor(this.compute);
    }

    public String nameKey() {
        return "riven.affix." + this.id;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", this.id);
        tag.putString("attr", this.attr);
        tag.putDouble("value", this.value);
        tag.putBoolean("ben", this.beneficial);
        tag.putString("compute_mode", this.compute);
        return tag;
    }

    public static RivenAffix load(CompoundTag tag) {
        String compute = tag.contains("compute_mode")
                ? tag.getString("compute_mode")
                : RivenAffixDef.DEFAULT_COMPUTE;
        return new RivenAffix(tag.getString("id"), tag.getString("attr"),
                tag.getDouble("value"), tag.getBoolean("ben"), compute);
    }

}
