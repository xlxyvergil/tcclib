package com.xlxyvergil.tcclib.riven;

import javax.annotation.Nullable;
import java.util.List;

/** 裂罅类型，GENERAL 不受武器限制。 */
public enum RivenType {
    PISTOL("pistol"),
    RIFLE("rifle"),
    SHOTGUN("shotgun"),
    SNIPER("sniper"),
    SMG("smg"),
    MG("mg"),
    RPG("rpg"),
    GENERAL("general");

    private final String id;

    RivenType(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public String translationKey() {
        return "riven.type." + this.id;
    }

    public boolean isGeneral() {
        return this == GENERAL;
    }

    @Nullable
    public static RivenType byId(String id) {
        for (RivenType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    /** 可参与抽取的枪械类型，不含 GENERAL。 */
    public static List<RivenType> gunTypes() {
        return List.of(PISTOL, RIFLE, SHOTGUN, SNIPER, SMG, MG, RPG);
    }
}
