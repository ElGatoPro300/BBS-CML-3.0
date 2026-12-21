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
     * Writes emitters into the group form of a replay, with the keys they need.
     *
     * @param anchor what the places of the emitters are made relative to: what the replay stands at, or the difference that puts them in
     *               the place they play at when the replay is another one
     */
    static void writeInto(Replay replay, ParticleGroupForm form, List<PacketEmitterMerger.Emitter> emitters, double[] anchor)
    {
        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, anchor);

        if (replay.form.get() != form)
        {
            replay.form.set(form);
        }

        /* A continuous emitter goes on while its packets come: it is switched off the tick after the last one */
        for (PacketEmitterWriter.Written emitter : written)
        {
            if (!emitter.fires().isEmpty())
            {
                /* A pooled slot is on only at the ticks it fires at; ticks that follow one another are one window */
                writeWindows(replay, emitter);
            }
            else if (emitter.continuous())
            {
                ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.start(), true);
                ReplayPropertyWriter.insert(replay, "emitters/" + emitter.id() + "/enabled", emitter.last() + 1, false);
            }

            /* One that moved keeps its place in the three tracks of its offset: one emitter, and not one for each place */
            for (PacketPathThinner.Key key : emitter.path())
            {
                String track = "emitters/" + emitter.id() + "/offset_";

                if (emitter.smooth())
                {
                    ReplayPropertyWriter.insertSmooth(replay, track + "x", key.tick(), (float) key.x());
                    ReplayPropertyWriter.insertSmooth(replay, track + "y", key.tick(), (float) key.y());
                    ReplayPropertyWriter.insertSmooth(replay, track + "z", key.tick(), (float) key.z());
                }
                else
                {
                    ReplayPropertyWriter.insert(replay, track + "x", key.tick(), (float) key.x());
                    ReplayPropertyWriter.insert(replay, track + "y", key.tick(), (float) key.y());
                    ReplayPropertyWriter.insert(replay, track + "z", key.tick(), (float) key.z());
                }
            }
        }
    }

    private static void writeWindows(Replay replay, PacketEmitterWriter.Written emitter)
    {
        String track = "emitters/" + emitter.id() + "/enabled";
        List<Integer> fires = emitter.fires();
        int from = fires.get(0);

        for (int i = 0; i < fires.size(); i++)
        {
            boolean end = i == fires.size() - 1 || fires.get(i + 1) != fires.get(i) + 1;

            if (end)
            {
                ReplayPropertyWriter.insert(replay, track, from, true);
                ReplayPropertyWriter.insert(replay, track, fires.get(i) + 1, false);

                if (i < fires.size() - 1)
                {
                    from = fires.get(i + 1);
                }
            }
        }
    }

    /**
     * @param anchor   what the places of the emitters are relative to
     * @param position where the replay stands
     * @param label    the name of the replay
     */
    static Replay write(Film film, List<PacketEmitterMerger.Emitter> emitters, double[] anchor, double[] position, String label)
    {
        return write(film, emitters, anchor, position, label, () -> {});
    }

    /** @param alsoInside what is done in the same change of the film, so it is one step of undo with the replay that is made */
    static Replay write(Film film, List<PacketEmitterMerger.Emitter> emitters, double[] anchor, double[] position, String label, Runnable alsoInside)
    {
        Replay[] made = {null};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleGroupForm form = new ParticleGroupForm();

            replay.label.set(label);
            replay.keyframes.x.insert(0F, position[0]);
            replay.keyframes.y.insert(0F, position[1]);
            replay.keyframes.z.insert(0F, position[2]);
            writeInto(replay, form, emitters, anchor);

            made[0] = replay;
            alsoInside.run();
        });

        return made[0];
    }
}
