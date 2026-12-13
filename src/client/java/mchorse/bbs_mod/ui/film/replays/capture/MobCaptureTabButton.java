package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;

/** A tab of the mob capture window: an icon and a name, with the accent color on the line of the one that is open. */
final class MobCaptureTabButton extends UIClickable<MobCaptureTabButton>
{
    static final int HEIGHT = 20;

    private static final int ICON_SPACE = 22;
    private static final int PADDING = 8;

    private final IKey label;
    private final Icon icon;
    private boolean selected;

    MobCaptureTabButton(IKey label, Icon icon, Consumer<MobCaptureTabButton> callback)
    {
        super(callback);

        this.label = label;
        this.icon = icon;

        this.h(HEIGHT);
        this.w(ICON_SPACE + MinecraftClient.getInstance().textRenderer.getWidth(label.get()) + PADDING);
    }

    void setSelected(boolean selected)
    {
        this.selected = selected;
    }

    @Override
    protected MobCaptureTabButton get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int accent = 0xFF000000 | BBSSettings.primaryColor();
        int color = this.hover || this.selected ? accent : Colors.WHITE;
        int textY = this.area.y + (this.area.h - context.batcher.getFont().getHeight()) / 2;

        if (this.selected)
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xFF1D1D1D);
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 2, accent);
        }
        else
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xDD17171B);
        }

        context.batcher.icon(this.icon, color, this.area.x + 11, this.area.y + this.area.h / 2, 0.5F, 0.5F);
        context.batcher.text(this.label.get(), this.area.x + ICON_SPACE, textY, color);
    }
}
