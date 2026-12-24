package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Compact paint controls backed by the shared BBS surface theme. */
public final class TextureEditorStyle
{
    public static final int TEXT = Colors.LIGHTER_GRAY;

    public static int panel()
    {
        return BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceDark();
    }

    public static int recessed()
    {
        return BBSSettings.isSurfaceBlur() ? 0x28000000 : BBSSettings.surfaceRecessed();
    }

    public static int bar()
    {
        return BBSSettings.isSurfaceBlur() ? 0x40000000 : BBSSettings.surfaceDark();
    }

    public static int outline()
    {
        return BBSSettings.surfaceOutline();
    }

    public static int hover()
    {
        return BBSSettings.primaryColor(Colors.A25);
    }

    public static int accentSoft()
    {
        return BBSSettings.primaryColor(Colors.A75);
    }

    public static int accent()
    {
        return BBSSettings.primaryColor(Colors.A100);
    }

    public static void selectionGradient(Batcher2D batcher, int x, int y, int ex, int ey)
    {
        int c1 = Colors.A50 | BBSSettings.primaryColor.get();
        int c2 = Colors.A50 | BBSSettings.secondaryColor.get();

        batcher.gradientHBox(x, y, ex, ey, c1, c2);
    }

    public static void divider(Batcher2D batcher, int x, int y, int h)
    {
        batcher.box(x, y, x + 1, y + h, outline());
    }

    private TextureEditorStyle()
    {}

    public static UIButton button(IKey label, Consumer<UIButton> action)
    {
        return new UIButton(label, action);
    }

    public static UIIcon icon(Icon icon, IKey label, Consumer<UIIcon> action)
    {
        return icon(() -> icon, label, action);
    }

    public static UIIcon icon(Supplier<Icon> icon, IKey label, Consumer<UIIcon> action)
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
                    this.area.render(context.batcher, hover());
                }

                super.renderSkin(context);
            }
        }.iconColor(TEXT).hoverColor(Colors.WHITE).activePrimary();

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
