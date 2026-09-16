package mchorse.bbs_mod.ui.framework.elements;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Foldable group of widgets with chevron header bar and smooth accordion animation.
 * Click the header to hide or show {@link #fields}.
 */
public class UISection extends UIElement
{
    private static final int BAR_H = 16;
    private static final int PADDING = 2;
    private static final float DURATION = 200F;

    public UILabel title;
    public UIElement fields;
    private Consumer<Boolean> toggleCallback;

    private boolean open = true;
    private float progress = 1F;
    private long lastTime;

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
        List<UIElement> children = this.fields.getChildren(UIElement.class);

        if (children.isEmpty())
        {
            return 0;
        }

        int h = 0;

        for (int i = 0; i < children.size(); i++)
        {
            UIElement child = children.get(i);
            int ch = child.resizer() == null ? 20 : child.resizer().getH();

            if (ch == 0)
            {
                ch = 20;
            }

            h += ch + child.margin.vertical();

            if (i > 0)
            {
                h += UIConstants.MARGIN;
            }
        }

        return h;
    }

    public int getTargetHeight()
    {
        int header = BAR_H + PADDING * 2;

        if (!this.open)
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

        if (!this.open || this.progress <= 0.2F)
        {
            return false;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();
        float dt = this.lastTime == 0L ? 0.016F : Math.min(0.1F, (now - this.lastTime) / DURATION);
        this.lastTime = now;

        if (this.open)
        {
            this.progress = Math.min(1F, this.progress + dt);
        }
        else
        {
            this.progress = Math.max(0F, this.progress - dt);

            if (this.progress <= 0F)
            {
                this.fields.setVisible(false);
            }
        }

        float eased = this.progress * this.progress * (3F - 2F * this.progress);
        int headerH = BAR_H + PADDING * 2;
        int fieldsH = this.getFieldsHeight();
        int fullExtra = fieldsH > 0 ? UIConstants.MARGIN + fieldsH : 0;
        int currentH = headerH + (int) (fullExtra * eased);

        if (this.area.h != currentH)
        {
            this.h(currentH);
            this.resizeClipPanels();
        }

        int bg = BBSSettings.isSurfaceBlur() ? 0x25000000 : BBSSettings.surfaceRecessed();
        int outline = BBSSettings.outlineFor(bg);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);

        if (this.progress < 1F)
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

    public UISection title(IKey title)
    {
        this.title.label = title;

        return this;
    }

    public boolean isExpanded()
    {
        return this.open;
    }

    public void toggle()
    {
        this.setExpanded(!this.open);
    }

    public void setExpanded(boolean expanded)
    {
        if (this.open == expanded)
        {
            return;
        }

        this.open = expanded;
        this.lastTime = System.currentTimeMillis();

        if (this.open)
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
    private void resizeClipPanels()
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

    private void paintBar(UIContext context, UILabel title)
    {
        Area bar = title.area;
        FontRenderer font = context.batcher.getFont();
        boolean hover = bar.isInside(context);
        boolean blur = BBSSettings.isSurfaceBlur();

        int headerBg;

        if (blur)
        {
            headerBg = hover ? 0x40000000 : 0x20000000;
        }
        else
        {
            headerBg = hover ? BBSSettings.surfaceLight() : BBSSettings.surfaceDark();
        }

        context.batcher.box(bar.x, bar.y, bar.ex(), bar.ey(), headerBg);

        Icon chevron = this.progress > 0.5F ? Icons.ARROW_DOWN : Icons.ARROW_RIGHT;
        int ix = bar.x + 4;
        int iy = bar.my() - chevron.h / 2;

        context.batcher.icon(chevron, hover ? Colors.WHITE : 0xFFCCCCCC, ix, iy);

        int textX = ix + chevron.w + 4;
        int maxW = Math.max(8, bar.ex() - textX - 4);
        String text = font.limitToWidth(title.label.get(), maxW);

        context.batcher.textShadow(text, textX, bar.my() - font.getHeight() / 2, Colors.WHITE);

        if (this.progress > 0.05F)
        {
            int bg = blur ? 0x25000000 : BBSSettings.surfaceRecessed();
            int outline = BBSSettings.outlineFor(bg);
            int lineAlpha = (int) (Math.min(1F, this.progress * 2F) * 255);
            int headerOutline = (lineAlpha << 24) | (outline & 0x00FFFFFF);

            context.batcher.box(bar.x, bar.ey(), bar.ex(), bar.ey() + 1, headerOutline);
        }
    }
}
