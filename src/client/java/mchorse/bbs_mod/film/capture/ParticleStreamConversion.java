package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;

import java.util.Set;
import java.util.function.IntPredicate;

/**
 * The bridge from a Particle stream to a Particle group: the part of the stream that plays (its types, its range, its shift) becomes the
 * emitters of a group in a new replay at the place of the stream, which the stream leaves as it is.
 */
public final class ParticleStreamConversion
{
    private ParticleStreamConversion()
    {}

    /** What converting would make, with no change. */
    public static ParticleStreamBridge.Plan preview(ParticleStreamForm form)
    {
        return preview(ParticleStream.parse(form.events.get()), form, (index) -> true);
    }

    /** The same for a stream that was read already, so a panel that asks again and again does not read the text each time. */
    public static ParticleStreamBridge.Plan preview(ParticleStream stream, ParticleStreamForm form)
    {
        return preview(stream, form, (index) -> true);
    }

    /** The same for the events that {@code chosen} says only: the part of a stream that is taken. */
    public static ParticleStreamBridge.Plan preview(ParticleStream stream, ParticleStreamForm form, IntPredicate chosen)
    {
        Set<String> types = ParticleTypeFilter.parse(form.types.get());

        return ParticleStreamBridge.plan(stream, (particle) -> ParticleTypeFilter.accepts(types, particle), form.shift.get(), form.from.get(), form.to.get(),
            PacketEmitterMerger.DEFAULT_LIMIT, chosen);
    }

    /** @return the film that is open and holds the form (or is being edited from a form editor), or {@code null} */
    public static Film filmOf(Form form)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
        Film film = panel == null ? null : panel.getData();

        return film != null && replayOf(film, form) != null ? film : null;
    }

    /**
     * Makes the group of what plays.
     *
     * @return what was made, or {@code null} when the form is in no replay of the film
     */
    public static ParticleStreamBridge.Plan convert(Film film, ParticleStreamForm form)
    {
        return convert(film, form, ParticleStream.parse(form.events.get()), (index) -> true, false);
    }

    /**
     * Makes the group of a part of what plays.
     *
     * @param chosen which events of the stream are the part
     * @param remove whether the events that were made into emitters leave the stream, in the same step of undo as the new replay
     * @return what was made, or {@code null} when the form is in no replay of the film
     */
    public static ParticleStreamBridge.Plan convert(Film film, ParticleStreamForm form, ParticleStream stream, IntPredicate chosen, boolean remove)
    {
        Replay source = replayOf(film, form);

        if (source == null)
        {
            return null;
        }

        ParticleStreamBridge.Plan plan = preview(stream, form, chosen);

        if (plan.emitters().isEmpty())
        {
            return plan;
        }

        /* The places of the stream are relative to its replay, so the group stands at the replay of the stream, moved to its first place */
        double[] anchor = PacketEmitterWriter.anchor(plan.emitters());
        double[] position = {source.keyframes.x.interpolate(0F) + anchor[0], source.keyframes.y.interpolate(0F) + anchor[1], source.keyframes.z.interpolate(0F) + anchor[2]};
        Set<String> types = ParticleTypeFilter.parse(form.types.get());
        int shift = form.shift.get();

        PacketGroupReplay.write(film, plan.emitters(), anchor, position, UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_LABEL.get(), () ->
        {
            if (remove && plan.refused() == 0)
            {
                /* What was made into emitters leaves the stream: the events that played, were chosen and were not cut by the shift */
                form.events.set(stream.without((index) -> chosen.test(index) && stream.get(index).tick() + shift >= 0
                    && ParticleStreamBridge.plays(stream, index, (particle) -> ParticleTypeFilter.accepts(types, particle), form.from.get(), form.to.get())).toText());
            }
        });
        MobCaptureRecorder.refreshFilmUi(film);

        return plan;
    }

    static Replay replayOf(Film film, Form form)
    {
        for (Replay replay : film.replays.getList())
        {
            if (contains(replay.form.get(), form))
            {
                return replay;
            }
        }

        return editedReplay(film);
    }

    /**
     * The form editor works on a copy of the form of the replay, which is put back when it closes, so no replay holds the form that is being
     * edited. While the editor is open the replay it was opened for is the one the film shows.
     *
     * @return the replay the film shows when a form editor is open over it, or {@code null}
     */
    private static Replay editedReplay(Film film)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel == null || panel.getRoot() == null || panel.getRoot().getChildren(UIFormPalette.class).isEmpty())
        {
            return null;
        }

        Replay shown = panel.replayEditor.getReplay();

        return shown != null && film.replays.getList().contains(shown) ? shown : null;
    }

    private static boolean contains(Form root, Form target)
    {
        if (root == null)
        {
            return false;
        }

        if (root == target)
        {
            return true;
        }

        for (BodyPart part : root.parts.getAllTyped())
        {
            if (contains(part.getForm(), target))
            {
                return true;
            }
        }

        return false;
    }
}
