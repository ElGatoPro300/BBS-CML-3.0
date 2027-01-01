package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleIdList;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleListOverlay;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The types of particles a take records, or the ones it leaves out, as a list for each mode with a search and icons to add, take off,
 * copy and paste them. It reads and writes the text of {@link ParticleTypeFilter}, so a type of a mod that is not loaded is kept. With
 * none, every type is recorded in both modes.
 */
final class UIParticleTypesList extends UIElement
{
    private static final int BAR = 20;
    private static final int MODE_WIDTH = 100;
    private static final int LIST_TOP = (BAR + 4) * 2;
    private static final int HEIGHT = LIST_TOP + BAR + 120;

    private final ValueMobCaptureConditions prefs;
    /** The types of the current mode. */
    private final Set<String> types = new LinkedHashSet<>();
    private final TypeRows rows = new TypeRows();
    private final UISearchList<String> list = new UISearchList<>(this.rows).label(UIKeys.GENERAL_SEARCH);
    private final UIText empty = new UIText(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_EMPTY).color(Colors.LIGHTER_GRAY, true).textAnchorX(0.5F);
    private final UIText hint = new UIText().color(Colors.LIGHTER_GRAY, true);
    private final UIIcon remove;
    private final UIIcon clear;
    private final UIIcon copy;

    /** @param prefs the saved choices, which get each change at once */
    UIParticleTypesList(ValueMobCaptureConditions prefs)
    {
        this.prefs = prefs;

        UIIcon add = icon(Icons.ADD, UIKeys.GENERAL_ADD, this::openPicker);
        UIIcon paste = icon(Icons.PASTE, UIKeys.GENERAL_PASTE, this::paste);

        this.remove = icon(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.takeOff(this.rows.getCurrent()));
        this.clear = icon(Icons.TRASH, UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_CLEAR, () -> this.takeOff(List.copyOf(this.types)));
        this.copy = icon(Icons.COPY, UIKeys.GENERAL_COPY, this::copy);

        UIElement title = UI.label(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES).labelAnchor(0F, 0.5F);

        title.tooltip(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_TOOLTIP);

        UIElement bar = UI.row(0, 0, BAR, title, add, this.remove, this.clear, this.copy, paste);

        UICirculate mode = new UICirculate((b) ->
        {
            this.prefs.excludeParticleTypes.set(b.getValue() == 0);
            this.showMode();
        });

        mode.addLabel(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE);
        mode.addLabel(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE);
        mode.setValue(prefs.excludeParticleTypes.get() ? 0 : 1);
        mode.relative(this).x(0).y(BAR + 4).w(MODE_WIDTH).h(BAR);
        this.hint.relative(this).x(MODE_WIDTH + 6).y(BAR + 4).w(1F, -MODE_WIDTH - 6).h(BAR);

        bar.relative(this).x(0).y(0).w(1F).h(BAR);
        this.list.relative(this).x(0).y(LIST_TOP).w(1F).h(1F, -LIST_TOP);
        this.empty.relative(this.rows).x(6).y(0.5F, -10).w(1F, -12).h(20);

        this.add(bar, mode, this.hint, this.list, this.empty);
        this.w(1F).h(HEIGHT);
        this.showMode();
    }

    private static UIIcon icon(Icon icon, IKey tooltip, Runnable action)
    {
        UIIcon button = new UIIcon(icon, (b) -> action.run());

        button.tooltip(tooltip);

        return button;
    }

    /** Shows the list of the current mode and what the mode does. */
    private void showMode()
    {
        this.types.clear();
        this.types.addAll(ParticleTypeFilter.parse(this.prefs.particleTypes().get()));
        this.hint.text(this.prefs.excludeParticleTypes.get() ? UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE_HINT : UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE_HINT);
        this.fill();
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
            ResourceLocation id = ResourceLocation.tryParse(type);

            return id == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(id);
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
        this.prefs.particleTypes().set(String.join(", ", this.types));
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
