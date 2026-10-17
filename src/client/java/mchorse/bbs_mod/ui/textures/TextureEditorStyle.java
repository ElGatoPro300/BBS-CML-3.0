package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.function.Consumer;

/** Paint workspace colors and compact controls, scoped away from the dashboard theme. */
public final class TextureEditorStyle
{
    public static final int CANVAS = 0xff101316;
    public static final int PANEL = 0xff191c20;
    public static final int BAR = 0xff21252b;
    public static final int CONTROL = 0xff2a2e36;
    public static final int HOVER = 0xff373c46;
    public static final int ACCENT = 0xff3984ed;
    public static final int TEXT = 0xffc7d3e4;

    private TextureEditorStyle()
    {}

    public static UIButton button(IKey label, Consumer<UIButton> action)
    {
        return new UIButton(label, action).color(CONTROL, HOVER).textColor(TEXT, false);
    }

    public static UIIcon icon(Icon icon, IKey label, Consumer<UIIcon> action)
    {
        UIIcon result = new UIIcon(icon, action)
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = this.isHighlighted();
                this.active(selected);
                if (this.isEnabled() && this.hover && !selected)
                {
                    this.area.render(context.batcher, HOVER);
                }
                super.renderSkin(context);
            }
        }.iconColor(TEXT).hoverColor(0xffffffff).activeColor(ACCENT).activeBackground(ACCENT);
        result.tooltip(label);
        return result;
    }

    public static UITrackpad number(Consumer<Double> action)
    {
        return new UITrackpad(action)
        {
            @Override
            public boolean isSlider()
            {
                return false;
            }
        };
    }
}
