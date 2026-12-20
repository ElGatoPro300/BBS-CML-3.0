package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The window that picks which emitters of a Particle group are moved or copied: a list by pages of {@link #PAGE_SIZE}, a search by number,
 * name or particle, and shortcuts that pick the shown emitter, all the ones the search finds, or the ones with the particle of the shown one.
 * What is picked stays picked across pages and searches. Move and Copy hand the picked emitters, in the order of the group, to the callback.
 */
public final class UIParticleEmitterPickOverlay extends UIOverlayPanel
{
    private static final int PAGE_SIZE = 8;
    private static final int PADDING = 6;

    private final List<ParticleEmitterEntry> all;
    private final ParticleEmitterEntry shown;
    private final BiConsumer<List<ParticleEmitterEntry>, Boolean> callback;
    private final Set<ParticleEmitterEntry> picked = new LinkedHashSet<>();
    private final List<ParticleEmitterEntry> found = new ArrayList<>();
    private final UITextbox search = new UITextbox(null);
    private final UIElement rows = UI.column(2);
    private final UILabel pageLabel = UI.label(UIKeys.GENERAL_NONE);
    private final UILabel pickedLabel = UI.label(UIKeys.GENERAL_NONE);
    private final UIButton move;
    private final UIButton copy;
    private int page;

    /**
     * @param shown the emitter that is shown, or null
     * @param callback gets the picked emitters and whether they are moved (copied otherwise)
     */
    public static void open(UIContext context, List<ParticleEmitterEntry> all, ParticleEmitterEntry shown, BiConsumer<List<ParticleEmitterEntry>, Boolean> callback)
    {
        UIOverlay.addOverlay(context, new UIParticleEmitterPickOverlay(all, shown, callback), 320, 330);
    }

    private UIParticleEmitterPickOverlay(List<ParticleEmitterEntry> all, ParticleEmitterEntry shown, BiConsumer<List<ParticleEmitterEntry>, Boolean> callback)
    {
        super(UIKeys.PARTICLE_TRANSFER_SUBMENU);

        this.all = all;
        this.shown = shown;
        this.callback = callback;

        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.callback = (text) ->
        {
            this.page = 0;
            this.refresh();
        };

        UIButton pickShown = new UIButton(UIKeys.PARTICLE_TRANSFER_PICK_SHOWN, (b) -> this.pickShown());
        UIButton pickType = new UIButton(UIKeys.PARTICLE_TRANSFER_PICK_TYPE, (b) -> this.pickType());
        UIButton pickAll = new UIButton(UIKeys.PARTICLE_TRANSFER_PICK_ALL, (b) -> this.pickFound());
        UIButton pickNone = new UIButton(UIKeys.GENERAL_NONE, (b) ->
        {
            this.picked.clear();
            this.refresh();
        });

        UIIcon previous = new UIIcon(Icons.ARROW_LEFT, (b) -> this.turn(-1));
        UIIcon next = new UIIcon(Icons.ARROW_RIGHT, (b) -> this.turn(1));

        previous.tooltip(UIKeys.PRESETS_PAGE_PREVIOUS);
        next.tooltip(UIKeys.PRESETS_PAGE_NEXT);

        this.move = new UIButton(UIKeys.PARTICLE_TRANSFER_MOVE, (b) -> this.finish(true));
        this.copy = new UIButton(UIKeys.PARTICLE_TRANSFER_COPY, (b) -> this.finish(false));

        UIElement body = UI.column(5, PADDING,
            this.search,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, pickShown, pickType, pickAll, pickNone),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, previous, this.pageLabel, next, this.pickedLabel),
            this.rows,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.move, this.copy)
        );

        body.relative(this.content).w(1F).h(1F);
        this.content.add(body);
        this.refresh();
    }

    private void pickShown()
    {
        this.picked.clear();

        if (this.shown != null)
        {
            this.picked.add(this.shown);
        }

        this.refresh();
    }

    /** Picks the emitters with the particle of the shown one, in place of what was picked. */
    private void pickType()
    {
        this.picked.clear();

        if (this.shown != null)
        {
            for (ParticleEmitterEntry entry : this.all)
            {
                if (entry.particle.get().equals(this.shown.particle.get()))
                {
                    this.picked.add(entry);
                }
            }
        }

        this.refresh();
    }

    /** Adds all the emitters the search finds, in all the pages, to what is picked. */
    private void pickFound()
    {
        this.picked.addAll(this.found);
        this.refresh();
    }

    private void turn(int step)
    {
        this.page = ParticleEmitterTrackView.clamp(this.page + step, this.pages());
        this.refresh();
    }

    private int pages()
    {
        return Math.max(1, (this.found.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Hands the picked emitters on and closes the window. */
    private void finish(boolean moved)
    {
        List<ParticleEmitterEntry> chosen = new ArrayList<>();

        for (ParticleEmitterEntry entry : this.all)
        {
            if (this.picked.contains(entry))
            {
                chosen.add(entry);
            }
        }

        this.close();
        this.callback.accept(chosen, moved);
    }

    /** Finds the emitters that match the search: by their number, their id or their particle. */
    private void find()
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);

        this.found.clear();

        for (int i = 0; i < this.all.size(); i++)
        {
            ParticleEmitterEntry entry = this.all.get(i);
            String text = ((i + 1) + " " + entry.getId() + " " + entry.particle.get()).toLowerCase(Locale.ROOT);

            if (query.isEmpty() || text.contains(query))
            {
                this.found.add(entry);
            }
        }
    }

    /** Lists the page again, with the search, the page and the count of what is picked. */
    private void refresh()
    {
        this.find();
        this.page = ParticleEmitterTrackView.clamp(this.page, this.pages());
        this.rows.removeAll();

        for (int i = this.page * PAGE_SIZE; i < Math.min(this.found.size(), (this.page + 1) * PAGE_SIZE); i++)
        {
            ParticleEmitterEntry entry = this.found.get(i);
            String particle = entry.particle.get().isEmpty() ? UIKeys.GENERAL_NONE.get() : entry.particle.get();
            UIToggle row = new UIToggle(UIKeys.PARTICLE_TRANSFER_ROW.format(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTER.format(this.all.indexOf(entry) + 1).get(), particle),
                this.picked.contains(entry), (b) ->
                {
                    if (b.getValue())
                    {
                        this.picked.add(entry);
                    }
                    else
                    {
                        this.picked.remove(entry);
                    }

                    this.refreshCounts();
                });

            /* The shown emitter is the one in the color of the interface */
            if (entry == this.shown)
            {
                row.setColor(BBSSettings.primaryColor(Colors.A100), true);
            }

            this.rows.add(row);
        }

        this.refreshCounts();

        if (this.getParent() != null)
        {
            this.rows.resize();
        }
    }

    private void refreshCounts()
    {
        this.pageLabel.label = UIKeys.PARTICLE_TRANSFER_PAGE.format(this.page + 1, this.pages());
        this.pickedLabel.label = UIKeys.PARTICLE_TRANSFER_PICKED.format(this.picked.size());
        this.move.setEnabled(!this.picked.isEmpty());
        this.copy.setEnabled(!this.picked.isEmpty());
    }
}
