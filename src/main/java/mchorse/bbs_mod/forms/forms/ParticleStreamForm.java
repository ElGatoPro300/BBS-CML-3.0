package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * The particles of a heavy effect of the server (a tornado or a spiral of a plugin) as they were recorded: a compact list of events and no
 * emitters, so it has no tracks to edit. It can be filtered by type, cut to a range of ticks and shifted in time. It draws nothing itself:
 * the film that plays it makes the particles. The part of it that is worth editing can be turned into the emitters of a Particle group.
 */
public class ParticleStreamForm extends Form
{
    /** The events, as the text of {@link mchorse.bbs_mod.film.capture.ParticleStream#toText()}. */
    public final ValueString events = new ValueString("events", "");
    /** The particle types that play, as in the capture overlay; empty for all of them. */
    public final ValueString types = new ValueString("types", "");
    /** The ticks the whole stream is moved by. */
    public final ValueInt shift = new ValueInt("shift", 0, -1_000_000, 1_000_000);
    /** The first tick that plays, in the time of the stream. */
    public final ValueInt from = new ValueInt("from", 0, 0, Integer.MAX_VALUE);
    /** The last tick that plays, in the time of the stream; 0 for no end. */
    public final ValueInt to = new ValueInt("to", 0, 0, Integer.MAX_VALUE);

    public ParticleStreamForm()
    {
        super();

        /* None of these is a track: the stream is not animated, it is recorded */
        this.events.invisible();
        this.types.invisible();
        this.shift.invisible();
        this.from.invisible();
        this.to.invisible();

        this.add(this.events);
        this.add(this.types);
        this.add(this.shift);
        this.add(this.from);
        this.add(this.to);
    }
}
