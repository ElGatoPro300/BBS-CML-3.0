package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.PacketEmitterMerger;
import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.capture.ParticleStreamBridge;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleStreamParts;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleStreamPartsOverlay;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleTransferMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * The panel of a Particle stream: what it holds (events and ticks, as a summary, since a stream has no tracks to edit), a switch for each
 * kind of particle that says whether it plays, the types as text, the range of ticks that plays, the shift in time, and the effects the actions
 * take, with what the conversion would make shown under it. The actions (convert, take to a group, move, copy) are in the menu of the gear icon.
 */
public class UIParticleStreamFormPanel extends UIFormPanel<ParticleStreamForm>
{
    /** The kinds that have a switch; a stream of a plugin rarely has more than a few. */
    private static final int LISTED_KINDS = 12;
    /** The time between two readings of what the button would make, in milliseconds: a drag of a field asks for it all the time. */
    private static final long REFRESH = 200L;

    private final UILabel summary = UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY);
    private final UIElement kinds = UI.column(2);
    private final List<UIToggle> switches = new ArrayList<>();
    private final UILabel preview = UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY);
    private final UITextbox types;
    private final UITrackpad shift;
    private final UITrackpad from;
    private final UITrackpad to;
    private final UIButton part;

    private ParticleStream stream = ParticleStream.empty();
    /** The separate effects of what plays, and the key of what they were found with, so they are found again only when that changes. */
    private ParticleStreamParts parts = ParticleStreamParts.of(ParticleStream.empty(), (type) -> true, 0, 0);
    private String partsKey = "";
    /** The positions of the parts the buttons take, or none for all that plays: of the interface, not stored. */
    private final Set<Integer> chosen = new LinkedHashSet<>();
    private boolean filling;
    private boolean dirty = true;
    private long refreshed;

    public UIParticleStreamFormPanel(UIForm editor)
    {
        super(editor);

        this.types = new UITextbox(512, (text) ->
        {
            if (!this.filling)
            {
                this.form.types.set(text);
                this.syncSwitches();
                this.dirty = true;
            }
        }).border();
        this.types.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TYPES_TIP);
        this.shift = this.number((value) -> this.form.shift.set(value), -1_000_000);
        this.from = this.number((value) -> this.form.from.set(value), 0);
        this.to = this.number((value) -> this.form.to.set(value), 0);

        this.part = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART_ALL, (b) -> this.pickParts());
        this.part.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART_TIP);

        UIIcon streamOptions = new UIIcon(Icons.GEAR, (b) -> this.openOptions());

        streamOptions.w(UIConstants.CONTROL_HEIGHT);
        streamOptions.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OPTIONS);

        this.options.add(
            UI.row(4, 0, UIConstants.CONTROL_HEIGHT, this.summary, streamOptions),
            this.kinds,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TYPES).marginTop(8), this.types,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SHIFT).marginTop(4), this.shift,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_FROM).marginTop(4), this.from,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TO).marginTop(4), this.to,
            this.part.marginTop(8),
            this.preview.marginTop(2)
        );
    }

    private UITrackpad number(IntConsumer write, int minimum)
    {
        return new UITrackpad((value) ->
        {
            if (!this.filling)
            {
                write.accept(value.intValue());
                this.dirty = true;
            }
        }).integer().limit(minimum, Integer.MAX_VALUE);
    }

    @Override
    public void startEdit(ParticleStreamForm form)
    {
        super.startEdit(form);

        this.filling = true;
        this.types.setText(form.types.get());
        this.shift.setValue(form.shift.get());
        this.from.setValue(form.from.get());
        this.to.setValue(form.to.get());
        this.filling = false;

        this.stream = ParticleStream.parse(form.events.get());
        this.chosen.clear();
        this.partsKey = "";
        this.describe();
        this.dirty = true;
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();

        if (this.dirty && now - this.refreshed >= REFRESH)
        {
            this.dirty = false;
            this.refreshed = now;
            this.refresh();
        }

        super.render(context);
    }

    /** What the stream holds: a summary, a switch for each kind of particle and the range it goes over as the help of the range fields. */
    private void describe()
    {
        this.kinds.removeAll();
        this.switches.clear();

        if (this.stream.size() == 0)
        {
            this.summary.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY;

            return;
        }

        this.summary.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SUMMARY.format(this.stream.size(), this.stream.firstTick(), this.stream.lastTick());
        this.from.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_RANGE_TIP.format(this.stream.firstTick(), this.stream.lastTick()));
        this.to.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_RANGE_TIP.format(this.stream.firstTick(), this.stream.lastTick()));

        int[] counts = new int[this.stream.kinds().size()];

        for (int i = 0; i < this.stream.size(); i++)
        {
            counts[this.stream.get(i).kind()] += 1;
        }

        Set<String> accepted = ParticleTypeFilter.parse(this.form.types.get());
        int listed = Math.min(LISTED_KINDS, counts.length);

        for (int i = 0; i < listed; i++)
        {
            String particle = this.stream.kinds().get(i).particle();
            UIToggle toggle = new UIToggle(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_FOLD.format(particle, counts[i]), ParticleTypeFilter.accepts(accepted, particle), (b) -> this.switched());

            this.switches.add(toggle);
            this.kinds.add(toggle);
        }

        if (counts.length > listed)
        {
            this.kinds.add(UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_MORE_KINDS.format(counts.length - listed)));
        }

        this.options.resize();
        this.resize();
    }

    /** A switch was changed: the types are the ones that are on, or nothing (all of them) when they all are. */
    private void switched()
    {
        if (this.filling)
        {
            return;
        }

        Set<String> accepted = ParticleTypeFilter.parse(this.form.types.get());
        Set<String> chosen = new LinkedHashSet<>();
        boolean all = true;

        for (int i = 0; i < this.stream.kinds().size(); i++)
        {
            String particle = this.stream.kinds().get(i).particle();
            boolean on = i < this.switches.size() ? this.switches.get(i).getValue() : ParticleTypeFilter.accepts(accepted, particle);

            if (on)
            {
                chosen.add(particle);
            }
            else
            {
                all = false;
            }
        }

        String text = all ? "" : String.join(", ", chosen);

        this.form.types.set(text);
        this.filling = true;
        this.types.setText(text);
        this.filling = false;
        this.dirty = true;
    }

    /** The text of the types was changed by hand: the switches follow it. */
    private void syncSwitches()
    {
        Set<String> accepted = ParticleTypeFilter.parse(this.form.types.get());

        this.filling = true;

        for (int i = 0; i < this.switches.size(); i++)
        {
            this.switches.get(i).setValue(ParticleTypeFilter.accepts(accepted, this.stream.kinds().get(i).particle()));
        }

        this.filling = false;
    }

    /** Shows what the button would make, and puts it out when there is nothing to make or no film to make it in. */
    private void refresh()
    {
        this.findParts();

        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream, this.form, this::isChosen);
        boolean nothing = plan.emitters().isEmpty();

        if (this.stream.size() == 0 || nothing)
        {
            this.preview.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY;
            this.preview.color = Colors.GRAY;
        }
        else if (plan.refused() > 0)
        {
            this.preview.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PREVIEW_CUT.format(plan.emitters().size(), plan.packets(), plan.refused());
            this.preview.color = Colors.RED;
        }
        else
        {
            this.preview.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PREVIEW.format(plan.emitters().size(), plan.packets());
            this.preview.color = plan.big() ? Colors.ORANGE : Colors.LIGHTEST_GRAY;
        }
    }

    /** The options of the stream, as a menu: what the buttons were, with a tip for each, and the ones that cannot be done now put out. */
    private void openOptions()
    {
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream, this.form, this::isChosen);
        boolean nothing = plan.emitters().isEmpty();
        IKey convertTip = film == null ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM
            : nothing ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY : UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_TIP;

        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT, () -> this.convert(false)).enabled(film != null && !nothing).tooltip(convertTip);
            menu.action(Icons.OUT, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE, () -> this.convert(true)).enabled(film != null && !nothing && plan.refused() == 0)
                .tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE_TIP);
            menu.action(Icons.MOVE_TO, UIKeys.PARTICLE_TRANSFER_MOVE, () -> this.send(true)).enabled(film != null).tooltip(UIKeys.PARTICLE_TRANSFER_TIP).separatorBefore();
            menu.action(Icons.COPY, UIKeys.PARTICLE_TRANSFER_COPY, () -> this.send(false)).enabled(film != null).tooltip(UIKeys.PARTICLE_TRANSFER_TIP);
        });
    }

    /** Asks where the chosen part goes, and sends it there. */
    private void send(boolean move)
    {
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);

            return;
        }

        UIParticleTransferMenu.open(this.getContext(), film, this.form, move, (destination) ->
        {
            ParticleTransfer.Outcome outcome = ParticleTransfer.fromStream(film, this.form, this.stream, this::isChosen, destination, move);

            if (move && outcome != null && outcome.moved() > 0)
            {
                this.stream = ParticleStream.parse(this.form.events.get());
                this.chosen.clear();
                this.partsKey = "";
                this.describe();
                this.dirty = true;
            }

            return outcome;
        });
    }

    /** Finds the separate effects of what plays, again only when the types, the range or the stream changed. */
    private void findParts()
    {
        String key = this.form.types.get() + '|' + this.form.from.get() + '|' + this.form.to.get() + '|' + this.stream.size();

        if (key.equals(this.partsKey))
        {
            return;
        }

        Set<String> types = ParticleTypeFilter.parse(this.form.types.get());

        this.partsKey = key;
        this.parts = ParticleStreamParts.of(this.stream, (particle) -> ParticleTypeFilter.accepts(types, particle), this.form.from.get(), this.form.to.get());
        this.chosen.removeIf((index) -> index >= this.parts.parts().size());
        this.labelPart();
    }

    private boolean isChosen(int index)
    {
        return this.chosen.isEmpty() || this.chosen.contains(this.parts.ownerOf(index));
    }

    /** Opens the window that picks which of the separate effects of what plays the buttons act on. */
    private void pickParts()
    {
        UIParticleStreamPartsOverlay.open(this.getContext(), this.parts.parts(), this.chosen, (picked) ->
        {
            this.chosen.clear();
            this.chosen.addAll(picked);
            this.labelPart();
            this.dirty = true;
        });
    }

    private void labelPart()
    {
        this.part.label = this.chosen.isEmpty() ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_PART_ALL : UIKeys.PARTICLE_TRANSFER_PICKED.format(this.chosen.size());
    }

    /**
     * Makes the emitters of the chosen part of what plays in a new replay; the author is asked first when they are many.
     *
     * @param remove whether the events that were made into emitters leave the stream
     */
    private void convert(boolean remove)
    {
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream, this.form, this::isChosen);

        if (film == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (plan.emitters().isEmpty())
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY);
        }
        else if (plan.big())
        {
            UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT,
                UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_BIG.format(plan.emitters().size()), (confirm) ->
                {
                    if (confirm)
                    {
                        this.make(film, remove);
                    }
                }));
        }
        else
        {
            this.make(film, remove);
        }
    }

    private void make(Film film, boolean remove)
    {
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.convert(film, this.form, this.stream, this::isChosen, remove);

        if (plan == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (plan.refused() > 0)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_CUT.format(plan.emitters().size(), plan.refused(), PacketEmitterMerger.DEFAULT_LIMIT));
        }
        else if (remove)
        {
            this.getContext().notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE_DONE.format(plan.emitters().size()));
            this.stream = ParticleStream.parse(this.form.events.get());
            this.chosen.clear();
            this.partsKey = "";
            this.describe();
            this.dirty = true;
        }
        else
        {
            this.getContext().notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_DONE.format(plan.emitters().size()));
        }
    }
}
