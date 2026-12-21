package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterKind;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.l10n.keys.IKey;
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
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The window that picks which emitters of a Particle group are moved or copied: a list by pages of {@link #PAGE_SIZE}, a search by number,
 * name or particle, and shortcuts that pick the shown emitter, all the ones the search finds, or the ones with the particle of the shown one.
 * What is picked stays picked across pages and searches. Move and Copy hand the picked emitters, in the order of the group, to the callback.
 *
 * <p>In the variant that picks a pair (EM1) exactly two emitters are picked, they have to be of the same kind (the first one picked sets it, so the
 * others are off), a third pick takes the place of the first, and there is a single button that hands the two on.</p>
 */
public final class UIParticleEmitterPickOverlay extends UIOverlayPanel
{
    private static final int PAGE_SIZE = 8;
    private static final int PADDING = 6;
    private static final int GAP = 5;
    private static final int LABEL_HEIGHT = 14;
    private static final int STRIP_HEIGHT = UIConstants.CONTROL_HEIGHT + 4;
    private static final int ROW_HEIGHT = UIConstants.CONTROL_HEIGHT;
    private static final int ROW_GAP = 2;
    private static final int TITLE_HEIGHT = 20;
    private static final int ICON = 28;
    private static final int ICON_GAP = 8;
    private static final int PAGER_HALF = 76;

    private final List<ParticleEmitterEntry> all;
    private final ParticleEmitterEntry shown;
    private final Picked callback;
    private final boolean pair;
    private final Set<ParticleEmitterEntry> picked = new LinkedHashSet<>();
    private final List<ParticleEmitterEntry> found = new ArrayList<>();
    private final UITextbox search = new UITextbox(null);
    private final UIElement rows = UI.column(ROW_GAP);
    private final UILabel pageLabel = UI.label(UIKeys.GENERAL_NONE);
    private final UILabel pickedLabel = UI.label(UIKeys.GENERAL_NONE, LABEL_HEIGHT);
    private final UIElement body;
    private final UIButton move;
    private UIButton copy;
    private int page;

    /** What is done with the emitters that were picked. */
    public interface Picked
    {
        /**
         * @param moved whether the emitters are moved (copied otherwise)
         * @param close closes the window; it stays open until whoever gets the emitters closes it
         */
        void accept(List<ParticleEmitterEntry> entries, boolean moved, Runnable close);
    }

    /** What is done with the two emitters that were picked to be merged. */
    public interface PairPicked
    {
        /** @param close closes the window; it stays open until whoever gets the emitters closes it */
        void accept(ParticleEmitterEntry first, ParticleEmitterEntry second, Runnable close);
    }

    /**
     * @param shown the emitter that is shown, or null
     * @param callback gets the picked emitters, and whether they are moved
     */
    public static void open(UIContext context, List<ParticleEmitterEntry> all, ParticleEmitterEntry shown, Picked callback)
    {
        UIOverlay.addOverlay(context, new UIParticleEmitterPickOverlay(all, shown, callback, false), 320, height());
    }

    /**
     * Opens the window that picks the two emitters to merge.
     *
     * @param callback gets the two, in the order of the group
     */
    public static void openPair(UIContext context, List<ParticleEmitterEntry> all, ParticleEmitterEntry shown, PairPicked callback)
    {
        UIOverlay.addOverlay(context, new UIParticleEmitterPickOverlay(all, shown, (entries, moved, close) -> callback.accept(entries.get(0), entries.get(1), close), true), 320, height());
    }

    /** The height the window needs: the title, then the column of the search, the label, the two strips, the page of rows, the count and the buttons. */
    private static int height()
    {
        int rows = PAGE_SIZE * ROW_HEIGHT + (PAGE_SIZE - 1) * ROW_GAP;
        int controls = UIConstants.CONTROL_HEIGHT + LABEL_HEIGHT + STRIP_HEIGHT + rows + STRIP_HEIGHT + LABEL_HEIGHT + UIConstants.CONTROL_HEIGHT;

        return TITLE_HEIGHT + 2 * PADDING + controls + 6 * GAP;
    }

    private UIParticleEmitterPickOverlay(List<ParticleEmitterEntry> all, ParticleEmitterEntry shown, Picked callback, boolean pair)
    {
        super(pair ? UIKeys.PARTICLE_MERGE_SUBMENU : UIKeys.PARTICLE_TRANSFER_SUBMENU);

        this.all = all;
        this.shown = shown;
        this.callback = callback;
        this.pair = pair;

        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.callback = (text) ->
        {
            this.page = 0;
            this.refresh();
        };

        UIElement picks = new UIElement();
        UIElement pager = new UIElement();

        picks.h(STRIP_HEIGHT);
        pager.h(STRIP_HEIGHT);

        /* Each strip sits on a soft plate of its own */
        picks.add(new UIRenderable((context) -> context.batcher.box(picks.area.x, picks.area.y, picks.area.ex(), picks.area.ey(), Colors.A12)));
        pager.add(new UIRenderable((context) -> context.batcher.box(pager.area.x, pager.area.y, pager.area.ex(), pager.area.ey(), Colors.A12)));

        /* Four icons, centered, each with its name as a tip: a text would be cut with the width there is. The pair has only two of them */
        this.place(picks, this.icon(Icons.VISIBLE, UIKeys.PARTICLE_TRANSFER_PICK_SHOWN, this::pickShown), this.pair ? 1 : 0);

        if (!this.pair)
        {
            this.place(picks, this.icon(Icons.PARTICLE, UIKeys.PARTICLE_TRANSFER_PICK_TYPE, this::pickType), 1);
            this.place(picks, this.icon(Icons.CHECKMARK, UIKeys.PARTICLE_TRANSFER_PICK_ALL, this::pickFound), 2);
        }

        this.place(picks, this.icon(Icons.DISABLED, UIKeys.GENERAL_NONE, () ->
        {
            this.picked.clear();
            this.refresh();
        }), this.pair ? 2 : 3);

        /* The pager is a strip centered in the window: an arrow, the page, an arrow */
        UIIcon previous = this.icon(Icons.ARROW_LEFT, UIKeys.PRESETS_PAGE_PREVIOUS, () -> this.turn(-1));
        UIIcon next = this.icon(Icons.ARROW_RIGHT, UIKeys.PRESETS_PAGE_NEXT, () -> this.turn(1));

        previous.relative(pager).x(0.5F, -PAGER_HALF).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        next.relative(pager).x(0.5F, PAGER_HALF - ICON).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        this.pageLabel.labelAnchor(0.5F, 0.5F).relative(pager).x(0.5F, -PAGER_HALF + ICON).y(2).w(2 * PAGER_HALF - 2 * ICON).h(UIConstants.CONTROL_HEIGHT);
        pager.add(previous, this.pageLabel, next);

        this.pickedLabel.labelAnchor(0.5F, 0.5F);

        this.move = new UIButton(this.pair ? UIKeys.PARTICLE_MERGE_BUTTON : UIKeys.PARTICLE_TRANSFER_MOVE, (b) -> this.finish(true));

        if (!this.pair)
        {
            this.copy = new UIButton(UIKeys.PARTICLE_TRANSFER_COPY, (b) -> this.finish(false));
        }

        this.body = UI.column(GAP, PADDING,
            this.search,
            UI.label(this.pair ? UIKeys.PARTICLE_MERGE_HINT : UIKeys.PARTICLE_TRANSFER_FILTERS, LABEL_HEIGHT),
            picks,
            this.rows,
            pager,
            this.pickedLabel,
            this.pair ? UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.move) : UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.move, this.copy)
        );

        this.body.relative(this.content).w(1F).h(1F);
        this.content.add(this.body);
        this.refresh();
    }

    private UIIcon icon(Icon icon, IKey tip, Runnable action)
    {
        UIIcon made = new UIIcon(icon, (b) -> action.run());

        made.tooltip(tip);

        return made;
    }

    /** Puts an icon in the strip of icons, which is centered: {@code slot} counts from the left. */
    private void place(UIElement strip, UIIcon icon, int slot)
    {
        icon.relative(strip).x(0.5F, (slot - 2) * (ICON + ICON_GAP) + ICON_GAP / 2).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        strip.add(icon);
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

    /** Picks an emitter; in the pair, a third one takes the place of the first that was picked. */
    private void pick(ParticleEmitterEntry entry)
    {
        if (this.pair && this.picked.size() >= 2)
        {
            this.picked.remove(this.picked.iterator().next());
        }

        this.picked.add(entry);
    }

    /** Whether an emitter can be picked: in the pair, only the ones that are of the kind of what is picked, or any when nothing is. */
    private boolean pickable(ParticleEmitterEntry entry)
    {
        return !this.pair || this.picked.isEmpty() || this.picked.contains(entry) || ParticleEmitterKind.same(this.picked.iterator().next(), entry);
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

        this.callback.accept(chosen, moved, this::close);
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
                        this.pick(entry);
                    }
                    else
                    {
                        this.picked.remove(entry);
                    }

                    this.refresh();
                });

            row.h(ROW_HEIGHT);
            row.setEnabled(this.pickable(entry));

            /* The shown emitter is the one in the color of the interface */
            if (entry == this.shown)
            {
                row.setColor(BBSSettings.primaryColor(Colors.A100), true);
            }

            this.rows.add(row);
        }

        this.refreshCounts();

        /* The whole column is laid out again, not only the rows: laying out only the rows moved them down a little more with each page */
        if (this.getParent() != null)
        {
            this.body.resize();
        }
    }

    private void refreshCounts()
    {
        this.pageLabel.label = UIKeys.PARTICLE_TRANSFER_PAGE.format(this.page + 1, this.pages());
        this.pickedLabel.label = UIKeys.PARTICLE_TRANSFER_PICKED.format(this.picked.size());
        this.move.setEnabled(this.pair ? this.picked.size() == 2 : !this.picked.isEmpty());

        if (this.copy != null)
        {
            this.copy.setEnabled(!this.picked.isEmpty());
        }
    }
}
