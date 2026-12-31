package com.xlxyvergil.xlvlib.workbench.menu;

import net.minecraft.resources.ResourceLocation;

/** Correlation key, not authority. pageId identifies the source page even for a tab change. */
public record TeshinActionContext(int containerId, long session, ResourceLocation pageId,
                                  long revision, int requestId) {
    public record Select(TeshinActionContext context, ResourceLocation target) {}
    public enum Operation { PICK, SHIFT, HOTBAR }
    public enum Endpoint { HOST, INSTALLED, INVENTORY }
    /** Host index 0; installed local ordinal; inventory player index 0..35. Unused hotbar = -1. */
    public record Exchange(TeshinActionContext context, int stateId, Operation operation,
                           Endpoint endpoint, int index, int hotbar) {}
}
