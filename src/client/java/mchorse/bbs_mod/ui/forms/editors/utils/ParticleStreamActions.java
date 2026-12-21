package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.PacketEmitterMerger;
import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.capture.ParticleStreamBridge;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.IntPredicate;

/**
 * What can be done with the events of a Particle stream: make emitters of them in a new replay, take them to a group (they leave the stream),
 * and move or copy them to another group or stream. The options menu of the form editor and the one of the timeline list them. The one that
 * asks says which events are taken and what to refresh when the stream changes, so the actions do not depend on a panel.
 */
public final class ParticleStreamActions
{
    private final ParticleStreamForm form;
    private final Host host;

    public ParticleStreamActions(ParticleStreamForm form, Host host)
    {
        this.form = form;
        this.host = host;
    }

    /** Adds the options of the stream to a context menu, with a tip each and the ones that cannot be done now put out. */
    public void addTo(ContextMenuManager menu)
    {
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream(), this.form, this.host.chosen());
        boolean nothing = plan.emitters().isEmpty();
        IKey convertTip = film == null ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM
            : nothing ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY : UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_TIP;

        menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT, () -> this.convert(false)).enabled(film != null && !nothing).tooltip(convertTip);
        menu.action(Icons.OUT, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE, () -> this.convert(true)).enabled(film != null && !nothing && plan.refused() == 0)
            .tooltip(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE_TIP);
        menu.action(Icons.MOVE_TO, UIKeys.PARTICLE_TRANSFER_MOVE, () -> this.send(true)).enabled(film != null).tooltip(UIKeys.PARTICLE_TRANSFER_TIP).separatorBefore();
        menu.action(Icons.COPY, UIKeys.PARTICLE_TRANSFER_COPY, () -> this.send(false)).enabled(film != null).tooltip(UIKeys.PARTICLE_TRANSFER_TIP);
    }

    /** The events of the stream as they are now. */
    private ParticleStream stream()
    {
        return ParticleStream.parse(this.form.events.get());
    }

    /** Asks where the chosen events go, and sends them there. */
    private void send(boolean move)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);

            return;
        }

        UIParticleTransferMenu.open(context, film, this.form, move, (destination) ->
        {
            ParticleTransfer.Outcome outcome = ParticleTransfer.fromStream(film, this.form, this.stream(), this.host.chosen(), destination, move);

            if (move && outcome != null && outcome.moved() > 0)
            {
                this.host.changed();
            }

            return outcome;
        });
    }

    /**
     * Makes the emitters of the chosen events in a new replay; the author is asked first when they are many.
     *
     * @param remove whether the events that were made into emitters leave the stream
     */
    private void convert(boolean remove)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(this.stream(), this.form, this.host.chosen());

        if (film == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (plan.emitters().isEmpty())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_EMPTY);
        }
        else if (plan.big())
        {
            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT,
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
        UIContext context = this.host.context();
        ParticleStreamBridge.Plan plan = ParticleStreamConversion.convert(film, this.form, this.stream(), this.host.chosen(), remove);

        if (plan == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_NO_FILM);
        }
        else if (plan.refused() > 0)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_CUT.format(plan.emitters().size(), plan.refused(), PacketEmitterMerger.DEFAULT_LIMIT));
        }
        else if (remove)
        {
            context.notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TAKE_DONE.format(plan.emitters().size()));
            this.host.changed();
        }
        else
        {
            context.notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_STREAM_CONVERT_DONE.format(plan.emitters().size()));
        }
    }

    /** What the actions need from whoever shows the stream. */
    public interface Host
    {
        UIContext context();

        /** @return which events of the stream the actions take, by their position in it */
        IntPredicate chosen();

        /** The events of the stream changed (some left it): whatever lists them is made again. */
        void changed();
    }
}
