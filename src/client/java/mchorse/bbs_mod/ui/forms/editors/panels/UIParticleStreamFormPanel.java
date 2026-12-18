package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * The panel of a Particle stream: what it holds (events, ticks and kinds of particle, as a summary, since a stream has no tracks to
 * edit), the types that play, the range of ticks that plays and the shift in time.
 */
public class UIParticleStreamFormPanel extends UIFormPanel<ParticleStreamForm>
{
    /** The kinds that are listed one by one; a stream of a plugin rarely has more than a few. */
    private static final int LISTED_KINDS = 12;

    private final UILabel summary = UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY);
    private final UIElement kinds = UI.column(2);
    private final UITextbox types;
    private final UITrackpad shift;
    private final UITrackpad from;
    private final UITrackpad to;

    public UIParticleStreamFormPanel(UIForm editor)
    {
        super(editor);

        this.types = new UITextbox(512, (text) -> this.form.types.set(text)).border();
        this.types.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TYPES_TIP);
        this.shift = new UITrackpad((value) -> this.form.shift.set(value.intValue())).integer().limit(-1_000_000, 1_000_000);
        this.from = new UITrackpad((value) -> this.form.from.set(value.intValue())).integer().limit(0, Integer.MAX_VALUE);
        this.to = new UITrackpad((value) -> this.form.to.set(value.intValue())).integer().limit(0, Integer.MAX_VALUE);

        this.options.add(
            this.summary,
            this.kinds,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TYPES).marginTop(8), this.types,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SHIFT).marginTop(4), this.shift,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_FROM).marginTop(4), this.from,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TO).marginTop(4), this.to
        );
    }

    @Override
    public void startEdit(ParticleStreamForm form)
    {
        super.startEdit(form);

        this.types.setText(form.types.get());
        this.shift.setValue(form.shift.get());
        this.from.setValue(form.from.get());
        this.to.setValue(form.to.get());
        this.describe(ParticleStream.parse(form.events.get()));
    }

    /** What the stream holds, as a summary and a line for each kind of particle. */
    private void describe(ParticleStream stream)
    {
        this.kinds.removeAll();

        if (stream.size() == 0)
        {
            this.summary.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY;

            return;
        }

        this.summary.label = UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SUMMARY.format(stream.size(), stream.firstTick(), stream.lastTick());

        int[] counts = new int[stream.kinds().size()];

        for (int i = 0; i < stream.size(); i++)
        {
            counts[stream.get(i).kind()] += 1;
        }

        for (int i = 0; i < Math.min(LISTED_KINDS, counts.length); i++)
        {
            this.kinds.add(UI.label(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_FOLD.format(stream.kinds().get(i).particle(), counts[i])));
        }

        this.options.resize();
        this.resize();
    }
}
