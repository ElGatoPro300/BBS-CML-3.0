package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Dedicated CML 3.0 window overlay hosting {@link UIServerBehaviorsContentView}.
 */
public final class UIServerBehaviorsOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;

    private final UIServerBehaviorsContentView view;

    public UIServerBehaviorsOverlayPanel(UIDashboard dashboard)
    {
        super(UIKeys.COLLAB_BEHAVIORS_TITLE);

        this.resizable(520, 300);

        this.view = new UIServerBehaviorsContentView(dashboard, this::close);
        this.view.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(1F, -PADDING * 2);

        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.view.requestRefresh(true));
        refresh.tooltip(UIKeys.COLLAB_BEHAVIORS_REFRESH, Direction.BOTTOM);
        this.icons.addBefore(this.close, refresh);
        this.icons.resize();

        this.content.add(this.view);
    }
}
