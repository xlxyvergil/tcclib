package com.xlxyvergil.xlvlib.workbench.menu;

import net.minecraft.resources.ResourceLocation;
import java.util.concurrent.atomic.AtomicLong;

/** One outstanding client intent. Only the server allocates sessions or advances revisions. */
final class TeshinClock {
    private static final AtomicLong IDS = new AtomicLong();
    private final int container;
    private long session, revision;
    private int consumed;
    private ResourceLocation page = TeshinPages.BUILTIN.get(0);
    private TeshinActionContext pending;

    TeshinClock(int container, boolean client) {
        this.container = container;
        if (!client) session = IDS.incrementAndGet();
    }
    boolean exhausted() { return consumed == Integer.MAX_VALUE || revision == Long.MAX_VALUE; }
    ResourceLocation page() { return page; }
    TeshinActionContext snapshot() { return new TeshinActionContext(container, session, page, revision, consumed); }
    TeshinActionContext pending() { return pending; }
    boolean ready() { return session > 0 && pending == null && !exhausted(); }
    TeshinActionContext begin() {
        if (!ready()) return null;
        return pending = new TeshinActionContext(container, session, page, revision, consumed + 1);
    }
    boolean claim(TeshinActionContext request) {
        if (exhausted() || request.containerId() != container || request.session() != session
                || request.requestId() != consumed + 1) return false;
        ++consumed; // Burn even an out-of-date request; ABA must not revive it.
        return page.equals(request.pageId()) && revision == request.revision();
    }
    void advance(ResourceLocation target) { page = target; revision = Math.incrementExact(revision); }
    boolean sync(TeshinActionContext next, TeshinActionContext reply) {
        if (next.containerId() != container || next.session() <= 0 || session != 0 && session != next.session()
                || next.revision() < revision || next.requestId() < consumed || TeshinPages.tab(next.pageId()) < 0)
            return false;
        if (reply != null) {
            if (!reply.equals(pending) || next.requestId() != reply.requestId()) return false;
            pending = null;
        }
        session = next.session(); revision = next.revision(); consumed = next.requestId(); page = next.pageId();
        return true;
    }
}
