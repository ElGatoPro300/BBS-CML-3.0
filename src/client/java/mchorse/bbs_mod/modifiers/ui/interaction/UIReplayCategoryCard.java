package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Category picker tile: large icon, label below, tooltip on hover.
 */
public class UIReplayCategoryCard extends UIClickable<UIReplayCategoryCard>
{
    private static final int ICON_SIZE = 32;
    private static final int LABEL_GAP = 6;

    private final UIReplaysEditor.ReplayCategory category;

    public UIReplayCategoryCard(
        UIReplaysEditor.ReplayCategory category,
        Consumer<UIReplaysEditor.ReplayCategory> onPick
    )
    {
        super((card) ->
        {
            if (onPick != null)
            {
                onPick.accept(card.category);
            }
        });

        this.category = Objects.requireNonNull(category, "category");
        this.tooltip(category.tooltip);
    }

    public UIReplaysEditor.ReplayCategory getCategory()
    {
        return this.category;
    }

    @Override
    protected UIReplayCategoryCard get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        boolean hover = this.hover;
        int bg = hover ? BBSSettings.surfaceLight() : BBSSettings.surfaceRecessed();
        int outline = hover
            ? BBSSettings.primaryColor(Colors.A100)
            : BBSSettings.outlineFor(bg);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);

        if (hover)
        {
            /* Soft primary wash so the card reads as “active” beyond the border. */
            context.batcher.box(
                this.area.x,
                this.area.y,
                this.area.ex(),
                this.area.ey(),
                Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
            );
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline, hover ? 2 : 1);

        FontRenderer font = context.batcher.getFont();
        String label = this.category.label.get();
        int labelW = font.getWidth(label);
        int labelH = font.getHeight();
        int contentH = ICON_SIZE + LABEL_GAP + labelH;
        int top = this.area.my() - contentH / 2;
        int iconX = this.area.mx();
        int iconY = top + ICON_SIZE / 2;

        context.batcher.icon(
            this.category.icon,
            hover ? Colors.WHITE : Colors.LIGHTEST_GRAY,
            iconX,
            iconY,
            ICON_SIZE,
            ICON_SIZE,
            0.5F,
            0.5F
        );
        context.batcher.text(
            label,
            this.area.mx() - labelW / 2,
            top + ICON_SIZE + LABEL_GAP,
            Colors.WHITE,
            true
        );
    }
}
