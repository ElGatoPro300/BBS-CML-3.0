package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The main switch of a tab of the record menu, shown at its start: the icon of the tab, what it does, a summary of its choices and the
 * switch. A click anywhere on it turns it on or off.
 */
public final class UICaptureCard extends UIClickable<UICaptureCard>
{
    public static final int WIDTH = 260;
    public static final int HEIGHT = 142;

    private static final int PADDING = 14;
    private static final int ICON_SIZE = 32;
    private static final int TITLE_TOP = PADDING + ICON_SIZE + 8;
    private static final int SUMMARY_TOP = TITLE_TOP + 16;
    private static final int LINE_HEIGHT = 12;
    private static final int SUMMARY_LINES = 3;
    private static final int TOGGLE_WIDTH = 24;
    private static final int TOGGLE_HEIGHT = 14;
    private static final float OFF_OPACITY = 0.35F;

    private final Icon icon;
    private final IKey title;
    private final BooleanSupplier on;
    private final UIToggle toggle;
    private Supplier<List<IKey>> summary = List::of;

    /**
     * @param on  whether it is on, which can also be changed from its tab
     * @param set turns it on or off
     */
    public UICaptureCard(Icon icon, IKey title, BooleanSupplier on, Consumer<Boolean> set)
    {
        super((card) -> set.accept(!on.getAsBoolean()));

        this.icon = icon;
        this.title = title;
        this.on = on;
        this.toggle = new UIToggle(IKey.EMPTY, on.getAsBoolean(), (b) -> set.accept(b.getValue()));
        this.toggle.relative(this).x(0.5F).y(1F, -PADDING).w(TOGGLE_WIDTH).h(TOGGLE_HEIGHT).anchor(0.5F, 1F);

        this.wh(WIDTH, HEIGHT);
        this.add(this.toggle);
    }

    /** @param summary the lines under the title, three at most */
    public UICaptureCard summary(Supplier<List<IKey>> summary)
    {
        this.summary = summary;

        return this;
    }

    @Override
    protected UICaptureCard get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        boolean on = this.on.getAsBoolean();

        if (this.toggle.getValue() != on)
        {
            this.toggle.setValue(on);
        }

        UISurfaceControl.renderButton(context, this.area, BBSSettings.primaryColor.get(), BBSSettings.secondaryColor.get(), this.getHoverFactor(), false, on);

        FontRenderer font = context.batcher.getFont();
        String title = font.limitToWidth("\u00A7l" + this.title.get(), this.area.w - PADDING * 2);

        context.batcher.icon(this.icon, Colors.setA(Colors.WHITE, on ? 1F : OFF_OPACITY), this.area.mx(), this.area.y + PADDING, ICON_SIZE, ICON_SIZE, 0.5F, 0F);
        context.batcher.textShadow(title, this.area.mx(font.getWidth(title)), this.area.y + TITLE_TOP);
        this.renderSummary(context, font);
    }

    /** The lines start at the same place, in a block that is in the middle. */
    private void renderSummary(UIContext context, FontRenderer font)
    {
        List<String> lines = this.summary.get().stream().map((line) -> font.limitToWidth(line.get(), this.area.w - PADDING * 2)).toList();
        int width = lines.stream().mapToInt(font::getWidth).max().orElse(0);
        int y = this.area.y + SUMMARY_TOP + (SUMMARY_LINES - lines.size()) * LINE_HEIGHT / 2;

        for (String line : lines)
        {
            context.batcher.textShadow(line, this.area.mx(width), y, Colors.LIGHTER_GRAY);
            y += LINE_HEIGHT;
        }
    }
}
