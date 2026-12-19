package mchorse.bbs_mod.ui.framework.elements;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UISectionIdentity;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/**
 * Foldable group of widgets with chevron header bar and smooth accordion animation.
 * Click the header to hide or show {@link #fields}.
 */
public class UISection extends UIElement
{
    private static final int BAR_H = 16;
    private static final int PADDING = 2;

    public UILabel title;
    public UIElement fields;
    public final UIAnimation animation = new UIAnimation(UIAnimations.DURATION, Easing.HERMITE, 1F);
    private Consumer<Boolean> toggleCallback;
    private String stateId;
    private String restoredStatePath;
    private UIElement restoredParent;
    private IKey restoredTitle;
    private boolean plain;
    private Consumer<UIContext> underlay;
    private boolean hasAccent;
    private int accentColor;
    private int badgeCount = -1;

    public UISection()
    {
        this(IKey.EMPTY);
    }

    public UISection(IKey title)
    {
        super();

        this.title = new UILabel(title)
        {
            @Override
            public void render(UIContext context)
            {
                UISection.this.paintBar(context, this);
            }
        };
        this.title.relative(this).x(PADDING).y(PADDING).w(1F, -PADDING * 2).h(BAR_H);

        this.fields = new UIElement();
        this.fields.column(UIConstants.MARGIN).stretch().vertical().height(20);
        this.fields.relative(this).x(PADDING).y(PADDING + BAR_H + UIConstants.MARGIN).w(1F, -PADDING * 2);

        this.add(this.title, this.fields);
        this.h(this.getTargetHeight());
    }

    public UISection(IKey title, UIElement... elements)
    {
        this(title);

        for (UIElement element : elements)
        {
            this.fields.add(element);
        }

        this.h(this.getTargetHeight());
    }

    public UISection addFields(UIElement... elements)
    {
        this.fields.add(elements);
        this.h(this.getTargetHeight());

        return this;
    }

    public int getFieldsHeight()
    {
        if (this.area.w > 0)
        {
            this.fields.area.w = Math.max(1, this.area.w - PADDING * 2);
        }

        if (this.fields.getChildren().isEmpty())
        {
            return 0;
        }

        int h = this.fields.resizer().getH();

        if (h <= 0)
        {
            int sum = 0;

            for (IUIElement child : this.fields.getChildren())
            {
                if (child instanceof UIElement uie && uie.isVisible())
                {
                    int ch = uie.resizer() != null ? uie.resizer().getH() : uie.area.h;

                    sum += (ch <= 0 ? 20 : ch) + UIConstants.MARGIN;
                }
            }

            return Math.max(0, sum - UIConstants.MARGIN);
        }

        return h;
    }

    public int getTargetHeight()
    {
        int header = BAR_H + PADDING * 2;

        if (!this.isExpanded())
        {
            return header;
        }

        int fieldsH = this.getFieldsHeight();

        return fieldsH > 0 ? header + UIConstants.MARGIN + fieldsH : header;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.title.area.isInside(context))
        {
            this.toggle();

            return true;
        }

        if (!this.isExpanded() || this.animation.getProgress() <= 0.2F)
        {
            return false;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void resize()
    {
        if (this.canBeSeen())
        {
            this.restoreExpandedState(false);
        }

        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        this.restoreExpandedState();
        float eased = this.animation.update();
        int headerH = BAR_H + PADDING * 2;
        int fieldsH = this.getFieldsHeight();
        int fullExtra = fieldsH > 0 ? UIConstants.MARGIN + fieldsH : 0;
        int currentH = headerH + (int) (fullExtra * eased);

        if (this.animation.isClosed())
        {
            this.fields.setVisible(false);
        }
        else
        {
            this.fields.setVisible(true);
        }

        if (this.area.h != currentH)
        {
            this.h(currentH);
            this.resizeClipPanels();
        }

        int bg = BBSSettings.isSurfaceBlur() ? 0x25000000 : BBSSettings.surfaceRecessed();
        int outline = BBSSettings.outlineFor(bg);

        if (!this.plain)
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
        }

        if (this.underlay != null)
        {
            this.underlay.accept(context);
        }

        if (this.animation.isAnimating())
        {
            context.batcher.clip(this.area, context);
            super.render(context);
            context.batcher.unclip(context);
        }
        else
        {
            super.render(context);
        }
    }

    /**
     * Puts the height of the section where {@link #render} would put it once the content is laid out, without waiting for the next frame.
     * The height follows the content of the frame before, and a text that wraps only knows its lines once its width is laid out, so a
     * section that has just been mounted was drawn one frame short and then grew.
     */
    public void syncHeight()
    {
        if (this.animation.isAnimating())
        {
            return;
        }

        int target = this.getTargetHeight();

        if (this.area.h != target)
        {
            this.h(target);
        }
    }

    /** Paints something over the fill of the section and under its content, or nothing for {@code null}. */
    public UISection underlay(Consumer<UIContext> underlay)
    {
        this.underlay = underlay;

        return this;
    }

    /**
     * No recessed fill and no outline: the section sits on whatever surface it
     * is placed on, with only a faint header wash (a Blender-style panel group).
     */
    public UISection plain()
    {
        this.plain = true;

        return this;
    }

    public UISection title(IKey title)
    {
        this.title.label = title;

        return this;
    }

    public boolean isExpanded()
    {
        return this.animation.isForward();
    }

    /**
     * In-memory expand state used as the fallback when
     * {@link mchorse.bbs_mod.settings.values.ui.ValueEditorLayout#getSectionExpanded}
     * has no saved entry for this section. Call before the section is parented
     * so {@link #restoreExpandedState()} picks it up; does not write layout.
     */
    public UISection fallbackExpanded(boolean expanded)
    {
        this.animation.set(expanded ? 1F : 0F);
        this.fields.setVisible(expanded);
        this.h(this.getTargetHeight());

        return this;
    }

    public void toggle()
    {
        this.restoreExpandedState();
        this.setExpanded(!this.isExpanded());
    }

    /** Optional stable local id for sections whose titles are supplied dynamically. */
    public UISection stateId(String id)
    {
        this.stateId = id;
        this.restoredStatePath = null;

        return this;
    }

    public String getStateId()
    {
        return this.stateId;
    }

    public UISection accent(int color, int badgeCount)
    {
        this.hasAccent = true;
        this.accentColor = color | Colors.A100;
        this.badgeCount = badgeCount;

        return this;
    }

    /** Changes the number of the accent bar without touching its color; {@code -1} hides it. */
    public UISection badge(int badgeCount)
    {
        this.badgeCount = badgeCount;

        return this;
    }

    /** Back to the plain header bar. */
    public UISection clearAccent()
    {
        this.hasAccent = false;
        this.badgeCount = -1;

        return this;
    }

    public boolean hasAccent()
    {
        return this.hasAccent;
    }

    private void restoreExpandedState()
    {
        this.restoreExpandedState(true);
    }

    private void restoreExpandedState(boolean reflow)
    {
        if (this.getParent() == null || BBSSettings.editorLayoutSettings == null)
        {
            return;
        }

        if (this.restoredStatePath != null && this.restoredParent == this.getParent()
            && this.restoredTitle == this.title.label)
        {
            return;
        }

        String path = UISectionIdentity.resolve(this);
        this.restoredParent = this.getParent();
        this.restoredTitle = this.title.label;

        if (!path.equals(this.restoredStatePath))
        {
            this.restoredStatePath = path;
            boolean expanded = BBSSettings.editorLayoutSettings.getSectionExpanded(path, this.isExpanded());
            this.animation.set(expanded ? 1F : 0F);
            this.fields.setVisible(expanded);
            this.h(this.getTargetHeight());
            if (reflow)
            {
                this.resizeClipPanels();
            }
        }
    }

    public void setExpanded(boolean expanded)
    {
        if (this.animation.isForward() == expanded)
        {
            return;
        }

        this.animation.setForward(expanded);

        /* Constructor defaults do not replace a saved user choice. */
        if (this.restoredStatePath != null && BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setSectionExpanded(this.restoredStatePath, expanded);
        }

        if (expanded)
        {
            this.fields.setVisible(true);
        }

        this.resizeClipPanels();

        if (this.toggleCallback != null)
        {
            this.toggleCallback.accept(expanded);
        }
    }

    public UISection onToggle(Consumer<Boolean> callback)
    {
        this.toggleCallback = callback;

        return this;
    }

    /**
     * Reflow the owning scroll container.
     */
    public void resizeClipPanels()
    {
        UIElement element = this;

        while (element != null)
        {
            if (element instanceof UIScrollView)
            {
                element.resize();

                return;
            }

            element = element.getParent();
        }

        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
    }

    /**
     * Optional leading icon after the chevron (e.g. Replay binding track icon).
     * {@code null} or {@link Icons#NONE} skips the slot.
     */
    protected Icon getHeaderLeadingIcon()
    {
        return null;
    }

    /**
     * Optional RGB accent for header wash / subclasses. {@code 0} = none.
     * Alpha bits are ignored; callers apply their own.
     */
    protected int getHeaderAccentRgb()
    {
        return 0;
    }

    private void paintBar(UIContext context, UILabel title)
    {
        if (this.hasAccent)
        {
            this.paintAccentBar(context, title);

            return;
        }

        Area bar = title.area;
        FontRenderer font = context.batcher.getFont();
        boolean hover = bar.isInside(context);
        boolean blur = BBSSettings.isSurfaceBlur();

        int headerBg;

        if (this.plain)
        {
            headerBg = hover ? 0x30FFFFFF : 0x18FFFFFF;
        }
        else if (blur)
        {
            headerBg = hover ? 0x40000000 : 0x20000000;
        }
        else
        {
            headerBg = hover ? BBSSettings.surfaceLight() : BBSSettings.surfaceDark();
        }

        context.batcher.box(bar.x, bar.y, bar.ex(), bar.ey(), headerBg);

        int accentRgb = this.getHeaderAccentRgb() & Colors.RGB;

        if (accentRgb != 0)
        {
            /* Soft → fade header wash (2.2-style track / ColorfulContextAction). */
            context.batcher.gradientHBox(
                bar.x,
                bar.y,
                bar.ex(),
                bar.ey(),
                Colors.setA(accentRgb, 0.28F),
                Colors.setA(accentRgb, 0.04F)
            );
        }

        Icon chevron = this.animation.getProgress() > 0.5F ? Icons.VERTICAL_ARROW : Icons.HORIZONTAL_ARROW;
        int ix = bar.x + 4;
        int iy = bar.my() - chevron.h / 2;

        context.batcher.icon(chevron, hover ? Colors.WHITE : 0xFFCCCCCC, ix, iy);

        int cursor = ix + chevron.w + 4;
        Icon leading = this.getHeaderLeadingIcon();

        if (leading != null && leading != Icons.NONE && leading.w > 0)
        {
            context.batcher.icon(leading, hover ? Colors.WHITE : 0xFFCCCCCC, cursor, bar.my() - leading.h / 2);
            cursor += leading.w + 4;
        }

        int maxW = Math.max(8, bar.ex() - cursor - 4);
        String text = font.limitToWidth(title.label.get(), maxW);

        context.batcher.textShadow(text, cursor, bar.my() - font.getHeight() / 2, title.color);

        if (this.animation.getProgress() > 0.05F)
        {
            int bg = blur ? 0x25000000 : BBSSettings.surfaceRecessed();
            int outline = BBSSettings.outlineFor(bg);
            int lineAlpha = (int) (Math.min(1F, this.animation.getProgress() * 2F) * 255);
            int headerOutline = (lineAlpha << 24) | (outline & 0x00FFFFFF);

            context.batcher.box(bar.x, bar.ey(), bar.ex(), bar.ey() + 1, headerOutline);
        }
    }

    private void paintAccentBar(UIContext context, UILabel title)
    {
        Area bar = title.area;
        FontRenderer font = context.batcher.getFont();
        boolean hover = bar.isInside(context);

        context.batcher.box(bar.x, bar.y, bar.ex(), bar.ey(), hover ? 0x36000000 : 0x24000000);
        context.batcher.gradientHBox(bar.x, bar.y, bar.ex(), bar.ey(),
            Colors.setA(this.accentColor, hover ? 0.34F : 0.18F),
            Colors.setA(this.accentColor, hover ? 0.10F : 0.03F));
        context.batcher.box(bar.x, bar.y, bar.x + 2, bar.ey(), this.accentColor);
        context.batcher.box(bar.x, bar.ey() - 1, bar.ex(), bar.ey(), 0x18FFFFFF);

        Icon chevron = this.animation.getProgress() > 0.5F ? Icons.VERTICAL_ARROW : Icons.HORIZONTAL_ARROW;
        int chevronX = bar.ex() - chevron.w;
        int chevronY = bar.my() - chevron.h / 2;

        context.batcher.icon(chevron, hover ? Colors.WHITE : 0xFFD0D0D0, chevronX, chevronY);

        int textY = bar.my() - font.getHeight() / 2;
        int labelEndLimit = chevronX - 4;

        if (this.badgeCount >= 0)
        {
            String countText = String.valueOf(this.badgeCount);
            int countX = chevronX - font.getWidth(countText) - 2;

            context.batcher.textShadow(countText, countX, textY, Colors.setA(Colors.WHITE, hover ? 0.85F : 0.50F));
            labelEndLimit = countX - 6;
        }

        int textX = bar.x + 8;
        String text = font.limitToWidth(title.label.get(), Math.max(8, labelEndLimit - textX));

        /* A title given its own color (a dimmed one) keeps it */
        int color = title.color != Colors.WHITE ? title.color : (hover ? Colors.WHITE : 0xFFEAEAEA);

        context.batcher.textShadow(text, textX, textY, color);
    }
}
