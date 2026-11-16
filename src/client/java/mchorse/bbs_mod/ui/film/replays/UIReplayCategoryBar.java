package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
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

/** Compact category tabs using the shared strip's clipping and active marker. */
public class UIReplayCategoryBar extends UITabStrip
{
    public UIReplayCategoryBar(Supplier<ReplayCategory> active, Consumer<ReplayCategory> select)
    {
        super(ScrollDirection.HORIZONTAL);

        this.active(() -> active.get().ordinal());
        this.background(() -> 0xff10151e);
        this.fixed();
        this.row(0);

        for (ReplayCategory category : ReplayCategory.values())
        {
            UIIcon button = new UIIcon(category.icon, b -> select.accept(category))
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    boolean selected = active.get() == category;
                    int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                    if (selected || this.hover)
                    {
                        this.area.render(context.batcher, selected ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F) : Colors.A12);
                    }

                    if (category == ReplayCategory.ALL)
                    {
                        context.batcher.box(this.area.ex() - 1, this.area.y + 3, this.area.ex(), this.area.ey() - 3, Colors.setA(Colors.WHITE, 0.25F));
                    }
                    else
                    {
                        context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);
                    }

                    if (this.area.w < 62)
                    {
                        context.batcher.icon(category.icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F);
                    }
                    else
                    {
                        FontRenderer font = context.batcher.getFont();
                        String label = font.limitToWidth(category.label.get(), this.area.w - 26);

                        context.batcher.icon(category.icon, color, this.area.x + 3, this.area.my(), 0F, 0.5F);
                        context.batcher.textShadow(label, this.area.x + 22, this.area.my() - font.getHeight() / 2, color);
                    }
                }
            };

            button.wh(0, TimelineChrome.HEADER_HEIGHT);
            button.tooltip(category.tooltip, Direction.BOTTOM);
            this.addTab(button);
        }
    }

}
