package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The two stores of the variables timeline as icon tabs (tooltips on hover): the local variables of the selected replay and the
 * global variables of the film. Same chrome as the Replay / Clips tabs of the Modifiers timeline.
 */
final class UIVariableScopeBar extends UITabStrip
{
    UIVariableScopeBar(List<VariableScope> scopes, Supplier<VariableScope> active, Consumer<VariableScope> select)
    {
        super(ScrollDirection.HORIZONTAL);

        this.active(() -> scopes.indexOf(active.get()));
        this.background(() -> 0xff10151e);
        this.fixed();
        this.row(0);

        for (VariableScope scope : scopes)
        {
            Icon icon = icon(scope);
            UIIcon button = new UIIcon(icon, (b) -> select.accept(scope))
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    boolean selected = active.get() == scope;
                    int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                    if (selected || this.hover)
                    {
                        this.area.render(context.batcher, selected
                            ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                            : Colors.A12);
                    }

                    context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);
                    context.batcher.icon(icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F);
                }
            };

            button.wh(0, TimelineChrome.HEADER_HEIGHT);
            button.tooltip(tooltip(scope), Direction.BOTTOM);
            this.addTab(button);
        }
    }

    static Icon icon(VariableScope scope)
    {
        return scope == VariableScope.LOCAL ? Icons.USER : Icons.GLOBE;
    }

    static IKey tooltip(VariableScope scope)
    {
        return scope == VariableScope.LOCAL ? UIKeys.FILM_VARIABLES_LOCAL_TOOLTIP : UIKeys.FILM_VARIABLES_GLOBAL_TOOLTIP;
    }
}
