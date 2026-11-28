package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.structure.StructureCatalog;
import mchorse.bbs_mod.forms.structure.StructureFavorites;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Structure template list with inline favorite star toggle and clean display formatting.
 */
public final class UIStructureList extends UIStringList
{
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    private boolean stripVanillaPrefix;
    private Consumer<String> onToggleFavorite;

    public UIStructureList(Consumer<List<String>> callback)
    {
        super(callback);
    }

    public void setStripVanillaPrefix(boolean strip)
    {
        this.stripVanillaPrefix = strip;
    }

    public void onToggleFavorite(Consumer<String> callback)
    {
        this.onToggleFavorite = callback;
    }

    @Override
    protected String elementToString(UIContext context, int i, String element)
    {
        return StructureCatalog.formatDisplayName(element, this.stripVanillaPrefix);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsideStarZone(context.mouseX))
        {
            int visibleIndex = this.scroll.getIndex(context.mouseX, context.mouseY);
            String clicked = this.getElementAt(visibleIndex);

            if (clicked != null && this.onToggleFavorite != null)
            {
                this.onToggleFavorite.accept(clicked);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        String label = this.elementToString(context, i, element);
        int textMaxWidth = Math.max(0, this.area.w - STAR_ZONE_WIDTH - 10);
        String trimmed = context.batcher.getFont().limitToWidth(label, textMaxWidth);
        int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

        context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

        boolean favorite = StructureFavorites.isFavorite(element);

        if (favorite || hover || selected)
        {
            int starX = x + this.area.w - this.getStarOffset();
            int starY = y + this.scroll.scrollItemSize / 2;
            boolean starHover = hover && this.isInsideStarZone(context.mouseX);
            int color = favorite
                ? STAR_ACTIVE_COLOR
                : (starHover ? Colors.WHITE : STAR_INACTIVE_COLOR);

            context.batcher.icon(Icons.FAVORITE, color, starX, starY, 0.5F, 0.5F);
        }
    }

    private int getStarOffset()
    {
        int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;

        return STAR_ZONE_WIDTH / 2 + scrollbar;
    }

    private boolean isInsideStarZone(int mouseX)
    {
        int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
        int right = this.area.ex() - scrollbar;

        return mouseX >= right - STAR_ZONE_WIDTH && mouseX < right;
    }
}
