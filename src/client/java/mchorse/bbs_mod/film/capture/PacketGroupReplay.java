package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.List;

/** Makes a replay with a Particle group of the emitters of some packets: what the capture and the conversion of a stream both write. */
final class PacketGroupReplay
{
    private PacketGroupReplay()
    {}

    /**
     * @param anchor   what the places of the emitters are relative to
     * @param position where the replay stands
     * @param label    the name of the replay
     */
    static Replay write(Film film, List<PacketEmitterMerger.Emitter> emitters, double[] anchor, double[] position, String label)
    {
        Replay[] made = {null};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleGroupForm form = new ParticleGroupForm();
            List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, anchor);

            replay.form.set(form);
            replay.label.set(label);
            replay.keyframes.x.insert(0F, position[0]);
            replay.keyframes.y.insert(0F, position[1]);
            replay.keyframes.z.insert(0F, position[2]);

            /* A continuous emitter goes on while its packets come: it is switched off the tick after the last one */
            for (PacketEmitterWriter.Written emitter : written)
            {
                if (emitter.continuous())
                {
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.start(), true);
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.last() + 1, false);
                }

                /* One that moved keeps its place in the three tracks of its offset: one emitter, and not one for each place */
                for (PacketPathThinner.Key key : emitter.path())
                {
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_x", key.tick(), (float) key.x());
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_y", key.tick(), (float) key.y());
                    ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/offset_z", key.tick(), (float) key.z());
                }
            }

            made[0] = replay;
        });

        return made[0];
    }
}
