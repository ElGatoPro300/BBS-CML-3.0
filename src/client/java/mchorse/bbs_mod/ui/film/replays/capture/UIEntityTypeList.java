package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A list of types of entities, each with its name in the language of the game over its id, both of which the search reads. A click
 * gives the type away instead of selecting it.
 */
final class UIEntityTypeList extends UIList<String>
{
    private static final int ROW_HEIGHT = 24;
    private static final int ICON_SIZE = 16;

    private final Icon icon;
    private final Consumer<String> picked;
    private final Map<String, String> names = new HashMap<>();

    /** @param icon what a click does, shown on the row under the mouse */
    UIEntityTypeList(Icon icon, Consumer<String> picked)
    {
        super(null);

        this.icon = icon;
        this.picked = picked;
        this.scroll.scrollItemSize = ROW_HEIGHT;
        this.background();
    }

    /** Changes the types, without moving the scroll or losing the search. */
    void show(List<String> types, String search)
    {
        double scroll = this.scroll.getScroll();

        this.clear();
        this.add(types);
        this.sort();
        this.filter(search);
        this.scroll.setScroll(scroll);
    }

    @Override
    protected boolean sortElements()
    {
        this.list.sort((a, b) -> NaturalOrderComparator.compare(true, this.nameOf(a), this.nameOf(b)));

        return true;
    }

    @Override
    protected void applySelectionOnClick(int index)
    {
        this.picked.accept(this.list.get(index));
    }

    @Override
    protected void renderElementPart(UIContext context, String type, int i, int x, int y, boolean hover, boolean selected)
    {
        FontRenderer font = context.batcher.getFont();
        int width = this.area.w - ICON_SIZE - 12;

        context.batcher.textShadow(font.limitToWidth(this.nameOf(type), width), x + 4, y + 3, hover ? Colors.HIGHLIGHT : Colors.WHITE);
        context.batcher.textShadow(font.limitToWidth(type, width), x + 4, y + 13, Colors.GRAY);

        if (hover)
        {
            context.batcher.icon(this.icon, Colors.WHITE, this.area.ex() - ICON_SIZE - 6, y + (ROW_HEIGHT - ICON_SIZE) / 2);
        }
    }

    @Override
    protected String elementToString(UIContext context, int i, String type)
    {
        return this.nameOf(type) + " " + type;
    }

    /** The name in the language of the game; the id of a type of a mod that is not loaded. */
    private String nameOf(String type)
    {
        return this.names.computeIfAbsent(type, (id) ->
        {
            ResourceLocation key = ResourceLocation.tryParse(id);

            return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key) ? GameRegistries.value(BuiltInRegistries.ENTITY_TYPE, key).getDescription().getString() : id;
        });
    }
}
