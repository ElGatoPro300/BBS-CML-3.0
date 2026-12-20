package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The menu that asks where a part of a Particle stream or group goes: a new stream, a new group, or another one of the film. A move to
 * a replay that has a turn or a position that moves is asked about first, since only its position at tick 0 is used.
 */
public final class UIParticleTransferMenu
{
    private UIParticleTransferMenu()
    {}

    /**
     * @param move whether the part leaves its source: it is the label of the question, and what the caller does with it
     * @param send makes the transfer to a destination and says what it did
     */
    public static void open(UIContext context, Film film, Form source, boolean move, Function<ParticleTransfer.Destination, ParticleTransfer.Outcome> send)
    {
        /* A list with a search and a scroll, since a film can have many groups and streams: a menu would run off the screen */
        Map<String, ParticleTransfer.Destination> choices = new LinkedHashMap<>();

        choices.put(UIKeys.PARTICLE_TRANSFER_NEW_STREAM.get(), new ParticleTransfer.Destination(null, true));
        choices.put(UIKeys.PARTICLE_TRANSFER_NEW_GROUP.get(), new ParticleTransfer.Destination(null, false));

        for (ParticleTransfer.Destination destination : ParticleTransfer.destinations(film, source))
        {
            IKey kind = destination.stream() ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TITLE : UIKeys.FORMS_EDITORS_PARTICLE_GROUP_TITLE;
            String label = UIKeys.PARTICLE_TRANSFER_TARGET.format(kind.get(), destination.replay().label.get()).get();
            String unique = label;

            /* Replays can share a name, and the list tells its rows apart by their text */
            for (int copy = 2; choices.containsKey(unique); copy++)
            {
                unique = label + " (" + copy + ")";
            }

            choices.put(unique, destination);
        }

        UIListOverlayPanel panel = new UIListOverlayPanel(move ? UIKeys.PARTICLE_TRANSFER_MOVE : UIKeys.PARTICLE_TRANSFER_COPY, null);

        panel.addValues(choices.keySet());
        panel.callback((picked) ->
        {
            ParticleTransfer.Destination destination = picked.isEmpty() ? null : choices.get(picked.get(0));

            if (destination != null)
            {
                panel.close();
                go(context, film, source, move, destination, send);
            }
        });
        UIOverlay.addOverlay(context, panel, 320, 280);
    }

    private static void go(UIContext context, Film film, Form source, boolean move, ParticleTransfer.Destination destination,
        Function<ParticleTransfer.Destination, ParticleTransfer.Outcome> send)
    {
        if (ParticleTransfer.differs(film, source, destination))
        {
            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(move ? UIKeys.PARTICLE_TRANSFER_MOVE : UIKeys.PARTICLE_TRANSFER_COPY, UIKeys.PARTICLE_TRANSFER_WARN, (confirm) ->
            {
                if (confirm)
                {
                    finish(context, destination, send);
                }
            }));
        }
        else
        {
            finish(context, destination, send);
        }
    }

    private static void finish(UIContext context, ParticleTransfer.Destination destination, Function<ParticleTransfer.Destination, ParticleTransfer.Outcome> send)
    {
        ParticleTransfer.Outcome outcome = send.apply(destination);

        if (outcome == null || outcome.moved() == 0)
        {
            context.notifyError(UIKeys.PARTICLE_TRANSFER_NOTHING);
        }
        else
        {
            context.notifySuccess(UIKeys.PARTICLE_TRANSFER_DONE.format(outcome.moved(), outcome.stayed(), outcome.rough()));
        }
    }
}
