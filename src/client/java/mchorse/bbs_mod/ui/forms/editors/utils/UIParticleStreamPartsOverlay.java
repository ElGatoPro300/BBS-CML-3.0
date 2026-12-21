package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.capture.ParticleStreamParts;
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
import java.util.function.Consumer;

/**
 * The window that picks which separate effects of a Particle stream the actions on it take: a list by pages of {@link #PAGE_SIZE}, a search by
 * number or particle, and shortcuts that pick all the effects the search finds, the ones with the particles of those picked, or none. It is
 * built like the window that picks the emitters of a group. Nothing picked means all the effects, as the stream always did.
 */
public final class UIParticleStreamPartsOverlay extends UIOverlayPanel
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
    private static final int FILTERS = 3;

    private final List<ParticleStreamParts.Part> parts;
    private final Consumer<Set<Integer>> callback;
    private final Set<Integer> picked = new LinkedHashSet<>();
    private final List<Integer> found = new ArrayList<>();
    private final UITextbox search = new UITextbox(null);
    private final UIElement rows = UI.column(ROW_GAP);
    private final UILabel pageLabel = UI.label(UIKeys.GENERAL_NONE);
    private final UILabel pickedLabel = UI.label(UIKeys.GENERAL_NONE, LABEL_HEIGHT);
    private final UIElement body;
    private int page;

    /**
     * @param picked the positions of the effects that are picked now; empty for all of them
     * @param callback gets the positions of the effects that were picked when the window is accepted; empty for all of them
     */
    public static void open(UIContext context, List<ParticleStreamParts.Part> parts, Set<Integer> picked, Consumer<Set<Integer>> callback)
    {
        UIOverlay.addOverlay(context, new UIParticleStreamPartsOverlay(parts, picked, callback), 400, height());
    }

    /** The height the window needs: the title, then the column of the search, the label, the two strips, the page of rows, the count and the button. */
    private static int height()
    {
        int rows = PAGE_SIZE * ROW_HEIGHT + (PAGE_SIZE - 1) * ROW_GAP;
        int controls = UIConstants.CONTROL_HEIGHT + LABEL_HEIGHT + STRIP_HEIGHT + rows + STRIP_HEIGHT + LABEL_HEIGHT + UIConstants.CONTROL_HEIGHT;

        return TITLE_HEIGHT + 2 * PADDING + controls + 6 * GAP;
    }

    private UIParticleStreamPartsOverlay(List<ParticleStreamParts.Part> parts, Set<Integer> picked, Consumer<Set<Integer>> callback)
    {
        super(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART_TITLE);

        this.parts = parts;
        this.callback = callback;
        this.picked.addAll(picked);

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

        /* Each strip sits on a soft plate of its own, as in the window of the emitters of a group */
        picks.add(new UIRenderable((context) -> context.batcher.box(picks.area.x, picks.area.y, picks.area.ex(), picks.area.ey(), Colors.A12)));
        pager.add(new UIRenderable((context) -> context.batcher.box(pager.area.x, pager.area.y, pager.area.ex(), pager.area.ey(), Colors.A12)));

        this.place(picks, this.icon(Icons.CHECKMARK, UIKeys.PARTICLE_TRANSFER_PICK_ALL, this::pickFound), 0);
        this.place(picks, this.icon(Icons.PARTICLE, UIKeys.PARTICLE_TRANSFER_PICK_TYPE, this::pickType), 1);
        this.place(picks, this.icon(Icons.DISABLED, UIKeys.GENERAL_NONE, () ->
        {
            this.picked.clear();
            this.refresh();
        }), 2);

        UIIcon previous = this.icon(Icons.ARROW_LEFT, UIKeys.PRESETS_PAGE_PREVIOUS, () -> this.turn(-1));
        UIIcon next = this.icon(Icons.ARROW_RIGHT, UIKeys.PRESETS_PAGE_NEXT, () -> this.turn(1));

        previous.relative(pager).x(0.5F, -PAGER_HALF).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        next.relative(pager).x(0.5F, PAGER_HALF - ICON).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        this.pageLabel.labelAnchor(0.5F, 0.5F).relative(pager).x(0.5F, -PAGER_HALF + ICON).y(2).w(2 * PAGER_HALF - 2 * ICON).h(UIConstants.CONTROL_HEIGHT);
        pager.add(previous, this.pageLabel, next);

        this.pickedLabel.labelAnchor(0.5F, 0.5F);

        UIButton accept = new UIButton(UIKeys.GENERAL_OK, (b) ->
        {
            this.callback.accept(new LinkedHashSet<>(this.picked));
            this.close();
        });

        this.body = UI.column(GAP, PADDING,
            this.search,
            UI.label(UIKeys.PARTICLE_TRANSFER_FILTERS, LABEL_HEIGHT),
            picks,
            this.rows,
            pager,
            this.pickedLabel,
            accept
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
        int at = Math.round((slot - (FILTERS - 1) / 2F) * (ICON + ICON_GAP) - ICON / 2F);

        icon.relative(strip).x(0.5F, at).y(2).w(ICON).h(UIConstants.CONTROL_HEIGHT);
        strip.add(icon);
    }

    /** Adds all the effects the search finds, in all the pages, to what is picked. */
    private void pickFound()
    {
        this.picked.addAll(this.found);
        this.refresh();
    }

    /** Picks the effects with the particles of the ones that are picked, in place of them. */
    private void pickType()
    {
        Set<String> particles = new LinkedHashSet<>();

        for (int index : this.picked)
        {
            particles.add(this.parts.get(index).particle());
        }

        for (int i = 0; i < this.parts.size(); i++)
        {
            if (particles.contains(this.parts.get(i).particle()))
            {
                this.picked.add(i);
            }
        }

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

    /** Finds the effects that match the search: by their number or their particle. */
    private void find()
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);

        this.found.clear();

        for (int i = 0; i < this.parts.size(); i++)
        {
            String text = ((i + 1) + " " + this.parts.get(i).particle()).toLowerCase(Locale.ROOT);

            if (query.isEmpty() || text.contains(query))
            {
                this.found.add(i);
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
            int index = this.found.get(i);
            ParticleStreamParts.Part part = this.parts.get(index);
            UIToggle row = new UIToggle(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART.format(index + 1, this.parts.size(), part.particle(), part.events(),
                Math.round(part.center()[0]), Math.round(part.center()[1]), Math.round(part.center()[2])), this.picked.contains(index), (b) ->
            {
                if (b.getValue())
                {
                    this.picked.add(index);
                }
                else
                {
                    this.picked.remove(index);
                }

                this.refreshCounts();
            });

            row.h(ROW_HEIGHT);
            this.rows.add(row);
        }

        this.refreshCounts();

        /* The whole column is laid out again, not only the rows, or they would move down a little more with each page */
        if (this.getParent() != null)
        {
            this.body.resize();
        }
    }

    private void refreshCounts()
    {
        this.pageLabel.label = UIKeys.PARTICLE_TRANSFER_PAGE.format(this.page + 1, this.pages());
        this.pickedLabel.label = this.picked.isEmpty() ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART_ALL : UIKeys.PARTICLE_TRANSFER_PICKED.format(this.picked.size());
    }
}
