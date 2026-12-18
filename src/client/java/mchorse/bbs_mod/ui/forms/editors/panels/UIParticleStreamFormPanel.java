package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.PacketEmitterMerger;
import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.capture.ParticleStreamBridge;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * The panel of a Particle stream: what it holds (events and ticks, as a summary, since a stream has no tracks to edit), a switch for each
 * kind of particle that says whether it plays, the types as text, the range of ticks that plays, the shift in time, and the button that
 * makes emitters of what plays, with what it would make shown under it.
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
    private final UIButton convert;

    private ParticleStream stream = ParticleStream.empty();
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

        this.convert = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT, (b) -> this.convert());
        this.convert.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_TIP);

        this.options.add(
            this.summary,
            this.kinds,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TYPES).marginTop(8), this.types,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SHIFT).marginTop(4), this.shift,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_FROM).marginTop(4), this.from,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TO).marginTop(4), this.to,
            this.convert.marginTop(8),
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
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream, this.form);
        boolean nothing = plan.emitters().isEmpty();

        this.convert.setEnabled(film != null && !nothing);

        if (film == null)
        {
            this.convert.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (nothing)
        {
            this.convert.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY);
        }
        else
        {
            this.convert.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_TIP);
        }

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

    /** Makes the emitters of what plays now in a new replay; the author is asked first when they are many. */
    private void convert()
    {
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream, this.form);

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
                UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_BIG.format(plan.emitters().size(), ParticleEmitterTrackView.PAGE_SIZE), (confirm) ->
                {
                    if (confirm)
                    {
                        this.make(film);
                    }
                }));
        }
        else
        {
            this.make(film);
        }
    }

    private void make(Film film)
    {
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.convert(film, this.form);

        if (plan == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (plan.refused() > 0)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_CUT.format(plan.emitters().size(), plan.refused(), PacketEmitterMerger.DEFAULT_LIMIT));
        }
        else
        {
            this.getContext().notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_DONE.format(plan.emitters().size()));
        }
    }
}
