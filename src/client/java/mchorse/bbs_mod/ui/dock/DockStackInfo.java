package mchorse.bbs_mod.ui.dock;

import java.util.Collections;
import java.util.List;

/**
 * One dock leaf region: a single panel or a tabbed stack, with normalized bounds (0..1).
 */
public final class DockStackInfo
{
    public final List<String> panelIds;
    public final String activePanelId;
    public final float x;
    public final float y;
    public final float w;
    public final float h;

    public DockStackInfo(List<String> panelIds, String activePanelId, float x, float y, float w, float h)
    {
        this.panelIds = panelIds == null ? Collections.emptyList() : panelIds;
        this.activePanelId = activePanelId;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    public boolean isStacked()
    {
        return this.panelIds.size() > 1;
    }

    public String getAnchorPanelId()
    {
        return this.panelIds.isEmpty() ? "" : this.panelIds.get(0);
    }
}
