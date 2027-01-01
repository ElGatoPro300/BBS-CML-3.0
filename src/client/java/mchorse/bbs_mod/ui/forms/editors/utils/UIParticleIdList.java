package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.RegistryNamespaceCatalog;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** A list of types of particles by their ids: the picture of each, its name over its namespace, and an icon at the end that does something with it. */
public abstract class UIParticleIdList extends UIStringList
{
    private static final int ROW_HEIGHT = 30;
    private static final int PICTURE_SIZE = 20;
    private static final int ACTION_WIDTH = 22;

    private final Map<String, VanillaParticleIcon> icons = new HashMap<>();

    private static VanillaParticleIcon plainIcon(String id)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = ResourceLocation.tryParse(id);

        return new VanillaParticleIcon(settings);
    }

    protected UIParticleIdList(Consumer<List<String>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = ROW_HEIGHT;
        this.background();
    }

    /** Changes the picture of a type, for one with arguments (a block or a color). */
    public void setIcon(String id, ParticleSettings settings)
    {
        this.icons.put(id, new VanillaParticleIcon(settings));
    }

    /** The icon at the end of a row was clicked. */
    protected abstract void clickAction(String id);

    /** Draws the icon at the end of a row, 16 pixels wide. */
    protected abstract void renderAction(UIContext context, String id, int x, int y, boolean hover);

    /** Where the icons at the end of the rows start and end: the scroll bar, when there is one, is after them and keeps its own clicks. */
    private int actionLeft()
    {
        return this.actionRight() - ACTION_WIDTH;
    }

    private int actionRight()
    {
        return this.area.ex() - (this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0 && context.mouseX >= this.actionLeft() && context.mouseX < this.actionRight())
        {
            String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

            if (clicked != null)
            {
                this.clickAction(clicked);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderElementPart(UIContext context, String id, int i, int x, int y, boolean hover, boolean selected)
    {
        FontRenderer font = context.batcher.getFont();
        int iconX = x + 4;
        int iconY = y + (ROW_HEIGHT - PICTURE_SIZE) / 2;
        int textX = iconX + PICTURE_SIZE + 4;
        int width = Math.max(20, this.actionLeft() - textX - 4);

        context.batcher.box(iconX, iconY, iconX + PICTURE_SIZE, iconY + PICTURE_SIZE, Colors.A25);
        this.icons.computeIfAbsent(id, UIParticleIdList::plainIcon).draw(context, iconX + 1, iconY + 1, PICTURE_SIZE - 2, PICTURE_SIZE - 2, Colors.WHITE);
        context.batcher.textShadow(font.limitToWidth(id.substring(id.indexOf(':') + 1), width), textX, y + 4, hover || selected ? Colors.HIGHLIGHT : Colors.WHITE);
        context.batcher.textShadow(font.limitToWidth(RegistryNamespaceCatalog.extractNamespace(id), width), textX, y + 16, Colors.LIGHTEST_GRAY);
        this.renderAction(context, id, this.actionLeft() + 3, y + (ROW_HEIGHT - 16) / 2, hover);
    }
}
