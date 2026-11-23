package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Row with the icon, name and short id of a modifier ({@code Name · 1a2b3c4d}), as the stack list shows them. Hovering it shows a short
 * description of what the type does. The text is cut with an ellipsis when the row is narrow.
 */
public class UIModifierTitle extends UIElement
{
    private static final int ICON_SIZE = 16;
    private static final int GAP = 4;
    private static final int SHORT_ID = 8;
    private static final int TOOLTIP_WIDTH = 180;

    private final Modifier modifier;
    private final Icon icon;
    /** Tint of the bar and gradient of the row, without alpha (the layers set their own) */
    private final int accent;
    /** Width kept free at the right of the row for the "?" icon */
    private final int rightReserve;
    private final IKey name;

    public UIModifierTitle(Modifier modifier, int rightReserve)
    {
        super();

        this.modifier = modifier;
        this.rightReserve = rightReserve;

        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        this.icon = descriptor == null ? Icons.MORE : descriptor.getIcon();
        this.accent = descriptor == null ? Colors.WHITE & Colors.RGB : descriptor.getMenuAccentColor() & Colors.RGB;
        this.name = descriptor == null || modifier == null
            ? IKey.constant(modifier == null ? "" : modifier.getType().toString())
            : ModifierLabels.of(modifier, descriptor.getDisplayName());

        IKey description = descriptor == null ? null : descriptor.getDescription();

        if (description != null)
        {
            this.tooltip(description, TOOLTIP_WIDTH, Direction.TOP);
        }
    }

    @Override
    public void render(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        String id = this.modifier == null ? "" : this.modifier.instanceId.get();
        String shortId = id.length() > SHORT_ID ? id.substring(0, SHORT_ID) : id;
        String name = this.name.get();
        String suffix = shortId.isEmpty() ? "" : " · " + shortId;
        int textX = this.area.x + ICON_SIZE + GAP + 2;
        int textY = this.area.my() - font.getHeight() / 2;
        int available = this.area.w - ICON_SIZE - GAP * 2 - this.rightReserve;
        int nameW = font.getWidth(name);
        int hoverColor = this.area.isInside(context) ? Colors.HIGHLIGHT : Colors.WHITE;

        /* Same look as the colored entries of the context menus: a bar at the left and a gradient along the row */
        context.batcher.box(this.area.x, this.area.y, this.area.x + 2, this.area.ey(), Colors.A100 | this.accent);

        boolean hover = this.area.isInside(context);

        context.batcher.gradientHBox(this.area.x + 2, this.area.y, this.area.ex(), this.area.ey(), (hover ? Colors.A75 : Colors.A25) | this.accent, hover ? Colors.A25 | this.accent : this.accent);

        context.batcher.icon(this.icon, Colors.WHITE, this.area.x + 4, this.area.my() - this.icon.h / 2);

        /* The id is the part that is cut first, then the name */
        if (nameW + font.getWidth(suffix) > available)
        {
            suffix = nameW >= available ? "" : font.limitToWidth(suffix, available - nameW);
            name = nameW > available ? font.limitToWidth(name, available) : name;
            nameW = font.getWidth(name);
        }

        context.batcher.textShadow(name, textX, textY, hoverColor);

        if (!suffix.isEmpty())
        {
            context.batcher.textShadow(suffix, textX + nameW, textY, Colors.GRAY);
        }

        super.render(context);
    }
}
