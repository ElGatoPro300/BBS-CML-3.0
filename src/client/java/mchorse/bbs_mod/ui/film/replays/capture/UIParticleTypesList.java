package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleIdList;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleListOverlay;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The types of particles a take records, as a list with a search and icons to add, take off, copy and paste them. It reads and writes
 * the text of {@link ParticleTypeFilter}, so a type of a mod that is not loaded is kept. With none, every type is recorded.
 */
final class UIParticleTypesList extends UIElement
{
    private static final int BAR = 20;
    private static final int LIST_TOP = BAR + 4;
    private static final int HEIGHT = LIST_TOP + BAR + 120;

    private final Set<String> types;
    private final Consumer<String> callback;
    private final TypeRows rows = new TypeRows();
    private final UISearchList<String> list = new UISearchList<>(this.rows).label(UIKeys.GENERAL_SEARCH);
    private final UIText empty = new UIText(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_EMPTY).color(Colors.LIGHTER_GRAY, true).textAnchorX(0.5F);
    private final UIIcon remove;
    private final UIIcon clear;
    private final UIIcon copy;

    /** @param text the types separated by commas, as they are saved; the callback gets it after each change */
    UIParticleTypesList(String text, Consumer<String> callback)
    {
        this.types = ParticleTypeFilter.parse(text);
        this.callback = callback;

        UIIcon add = icon(Icons.ADD, UIKeys.GENERAL_ADD, this::openPicker);
        UIIcon paste = icon(Icons.PASTE, UIKeys.GENERAL_PASTE, this::paste);

        this.remove = icon(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.takeOff(this.rows.getCurrent()));
        this.clear = icon(Icons.TRASH, UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_CLEAR, () -> this.takeOff(List.copyOf(this.types)));
        this.copy = icon(Icons.COPY, UIKeys.GENERAL_COPY, this::copy);

        UIElement title = UI.label(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES).labelAnchor(0F, 0.5F);

        title.tooltip(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_TOOLTIP);

        UIElement bar = UI.row(0, 0, BAR, title, add, this.remove, this.clear, this.copy, paste);

        bar.relative(this).x(0).y(0).w(1F).h(BAR);
        this.list.relative(this).x(0).y(LIST_TOP).w(1F).h(1F, -LIST_TOP);
        this.empty.relative(this.rows).x(6).y(0.5F, -10).w(1F, -12).h(20);

        this.add(bar, this.list, this.empty);
        this.w(1F).h(HEIGHT);
        this.fill();
    }

    private static UIIcon icon(Icon icon, IKey tooltip, Runnable action)
    {
        UIIcon button = new UIIcon(icon, (b) -> action.run());

        button.tooltip(tooltip);

        return button;
    }

    /** The picker stays open, so several types can be added in a row; there too a chosen type can be taken off. */
    private void openPicker()
    {
        UIOverlay.addOverlay(this.getContext(), UIParticleListOverlay.picker(this.types::contains, (type) ->
        {
            if (!this.types.remove(type))
            {
                this.types.add(type);
            }

            this.changed();
        }), 480, 320);
    }

    private void takeOff(List<String> taken)
    {
        if (this.types.removeAll(new LinkedHashSet<>(taken)))
        {
            this.changed();
        }
    }

    /** Copies the selected types, or all of them when none is, as the same text that is saved. */
    private void copy()
    {
        Window.setClipboard(String.join(", ", this.rows.isDeselected() ? this.types : this.rows.getCurrent()));
    }

    /** Adds the types of the clipboard; any other text has none, so it says so. */
    private void paste()
    {
        Set<String> pasted = ParticleTypeFilter.parse(Window.getClipboard());

        pasted.removeIf((type) ->
        {
            Identifier id = Identifier.tryParse(type);

            return id == null || !Registries.PARTICLE_TYPE.containsId(id);
        });

        if (pasted.isEmpty())
        {
            this.getContext().notifyError(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_PASTE_NONE);
        }
        else if (this.types.addAll(pasted))
        {
            this.changed();
        }
    }

    private void changed()
    {
        this.fill();
        this.callback.accept(String.join(", ", this.types));
    }

    private void fill()
    {
        double scroll = this.rows.scroll.getScroll();

        this.rows.clear();
        this.rows.add(this.types);
        this.rows.sort();
        this.list.filter(this.list.search.getText(), false);
        this.rows.scroll.setScroll(scroll);

        this.empty.setVisible(this.types.isEmpty());
        this.clear.setEnabled(!this.types.isEmpty());
        this.copy.setEnabled(!this.types.isEmpty());
    }

    @Override
    public void render(UIContext context)
    {
        this.remove.setEnabled(!this.rows.isDeselected());

        super.render(context);
    }

    /** The chosen types: the icon at the end of a row takes its type off. */
    private final class TypeRows extends UIParticleIdList
    {
        private TypeRows()
        {
            super(null);

            this.multi();
        }

        @Override
        protected void clickAction(String id)
        {
            UIParticleTypesList.this.takeOff(List.of(id));
        }

        @Override
        protected void renderAction(UIContext context, String id, int x, int y, boolean hover)
        {
            if (hover)
            {
                context.batcher.icon(Icons.REMOVE, Colors.WHITE, x, y);
            }
        }
    }
}
