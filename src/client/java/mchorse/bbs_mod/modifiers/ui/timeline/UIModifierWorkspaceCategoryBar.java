package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Compact Replay / Clips workspace tabs; mirrors {@code UIReplayCategoryBar}. */
public class UIModifierWorkspaceCategoryBar extends UITabStrip
{
    public UIModifierWorkspaceCategoryBar(
        Supplier<ModifierFilmWorkspace> active,
        Consumer<ModifierFilmWorkspace> select
    )
    {
        super(ScrollDirection.HORIZONTAL);

        this.active(() -> active.get().ordinal());
        this.background(() -> 0xff10151e);
        this.fixed();
        this.row(0);

        for (ModifierFilmWorkspace workspace : ModifierFilmWorkspace.values())
        {
            UIIcon button = new UIIcon(workspace.icon, b -> select.accept(workspace))
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    boolean selected = active.get() == workspace;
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

                    if (this.area.w < 62)
                    {
                        context.batcher.icon(
                            workspace.icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F
                        );
                    }
                    else
                    {
                        FontRenderer font = context.batcher.getFont();
                        String label = font.limitToWidth(workspace.label.get(), this.area.w - 26);

                        context.batcher.icon(
                            workspace.icon, color, this.area.x + 3, this.area.my(), 0F, 0.5F
                        );
                        context.batcher.textShadow(
                            label, this.area.x + 22, this.area.my() - font.getHeight() / 2, color
                        );
                    }
                }
            };

            button.wh(0, TimelineChrome.HEADER_HEIGHT);
            button.tooltip(workspace.tooltip, Direction.BOTTOM);
            this.addTab(button);
        }
    }
}
