package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Compact Modifiers / Constraints / Clips workspace tabs, without the ones that are turned off. Always icon-only (tooltips on hover);
 * unlike replay’s denser category strip, wide slots would otherwise flip to labeled chrome once the label column finishes laying out.
 */
public class UIModifierWorkspaceCategoryBar extends UITabStrip
{
    private final Supplier<ModifierFilmWorkspace> selected;
    private final Consumer<ModifierFilmWorkspace> select;
    private final List<ModifierFilmWorkspace> shown = new ArrayList<>();

    public UIModifierWorkspaceCategoryBar(
        Supplier<ModifierFilmWorkspace> active,
        Consumer<ModifierFilmWorkspace> select
    )
    {
        super(ScrollDirection.HORIZONTAL);

        this.selected = active;
        this.select = select;
        this.active(() -> this.shown.indexOf(this.selected.get()));
        this.background(() -> 0xff10151e);
        this.fixed();
        this.row(0);
        this.rebuild();
    }

    /** Makes the tabs again, for when one of the families was turned on or off. */
    public void rebuild()
    {
        this.shown.clear();
        this.removeAll();

        for (ModifierFilmWorkspace workspace : ModifierFilmWorkspace.values())
        {
            if (!workspace.isEnabled())
            {
                continue;
            }

            UIIcon button = new UIIcon(workspace.icon, b -> this.select.accept(workspace))
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    boolean selected = UIModifierWorkspaceCategoryBar.this.selected.get() == workspace;
                    int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                    if (selected || this.hover)
                    {
                        this.area.render(context.batcher, selected
                            ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                            : Colors.A12);
                    }

                    context.batcher.box(
                        this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12
                    );
                    context.batcher.icon(
                        workspace.icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F
                    );
                }
            };

            button.wh(0, TimelineChrome.HEADER_HEIGHT);
            button.tooltip(workspace.tooltip, Direction.BOTTOM);
            this.shown.add(workspace);
            this.addTab(button);
        }
    }
}
