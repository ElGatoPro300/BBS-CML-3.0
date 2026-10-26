package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.styles.TooltipStyle;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.ArrayList;
import java.util.List;

/** Read-only preview of the properties actually stored by a Film layout preset. */
final class FilmLayoutPresetTooltip implements ITooltip
{
    private final List<IKey> lines = new ArrayList<>();

    FilmLayoutPresetTooltip(String name, MapType data)
    {
        this.lines.add(IKey.constant(name));
        if (data.has("resolution", BaseType.TYPE_MAP))
        {
            MapType size = data.getMap("resolution");
            if (size.getInt("width") >= 2 && size.getInt("height") >= 2)
            {
                this.lines.add(UIKeys.VIDEO_SETTINGS_RESOLUTION);
                this.lines.add(IKey.constant(size.getInt("width") + " × " + size.getInt("height")));
            }
        }

    }

    @Override
    public IKey getLabel()
    {
        return this.lines.getFirst();
    }

    @Override
    public void renderTooltip(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        TooltipStyle style = TooltipStyle.get();
        int rowHeight = font.getHeight() + 4;
        int count = Math.min(this.lines.size(), Math.max(1, (context.menu.height - 16) / rowHeight));
        int width = 0;
        for (int i = 0; i < count; i++)
        {
            width = Math.max(width, font.getWidth(this.lines.get(i).get()));
        }
        width = Math.max(1, Math.min(width, Math.min(300, context.menu.width - 16)));
        int height = count * rowHeight + 4;
        int x = Math.max(4, Math.min(context.mouseX + 12, context.menu.width - width - 12));
        int y = Math.max(4, Math.min(context.mouseY + 12, context.menu.height - height - 4));
        Area bounds = new Area();
        bounds.set(x, y, width + 8, height);
        style.renderBackground(context, bounds);

        for (int i = 0; i < count; i++)
        {
            String line = i == count - 1 && count < this.lines.size() ? "…" : this.lines.get(i).get();
            context.batcher.text(font.limitToWidth(line, width), x + 4, y + 4 + i * rowHeight, style.getTextColor());
        }
    }
}
