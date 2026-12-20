package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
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
        Map<String, Icon> icons = new HashMap<>();

        add(choices, icons, UIKeys.PARTICLE_TRANSFER_NEW_STREAM.get(), new ParticleTransfer.Destination(null, true), Icons.ADD);
        add(choices, icons, UIKeys.PARTICLE_TRANSFER_NEW_GROUP.get(), new ParticleTransfer.Destination(null, false), Icons.ADD);

        for (ParticleTransfer.Destination destination : ParticleTransfer.destinations(film, source))
        {
            IKey kind = destination.stream() ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TITLE : UIKeys.FORMS_EDITORS_PARTICLE_GROUP_TITLE;

            add(choices, icons, UIKeys.PARTICLE_TRANSFER_TARGET.format(kind.get(), destination.replay().label.get()).get(), destination,
                destination.stream() ? Icons.CONVERT : Icons.PARTICLE);
        }

        UIOverlayPanel[] panel = new UIOverlayPanel[1];
        DestinationList list = new DestinationList(icons, (picked) ->
        {
            ParticleTransfer.Destination destination = picked.isEmpty() ? null : choices.get(picked.get(0));

            if (destination != null)
            {
                panel[0].close();
                go(context, film, source, move, destination, send);
            }
        });
        UISearchList<String> search = new UISearchList<>(list).label(UIKeys.GENERAL_SEARCH);

        panel[0] = new UIOverlayPanel(move ? UIKeys.PARTICLE_TRANSFER_MOVE : UIKeys.PARTICLE_TRANSFER_COPY)
        {
            @Override
            protected void onAdd(UIElement parent)
            {
                super.onAdd(parent);

                this.getContext().focus(search.search);
            }
        };
        panel[0].resizable(200, 140);
        search.relative(panel[0].content).xy(6, 6).w(1F, -12).h(1F, -6);
        panel[0].content.add(search);
        list.add(choices.keySet());
        UIOverlay.addOverlay(context, panel[0], 320, 280);
    }

    /** Lists a destination under a name no other has, since the list tells its rows apart by their text (replays can share a name). */
    private static void add(Map<String, ParticleTransfer.Destination> choices, Map<String, Icon> icons, String label, ParticleTransfer.Destination destination, Icon icon)
    {
        String unique = label;

        for (int copy = 2; choices.containsKey(unique); copy++)
        {
            unique = label + " (" + copy + ")";
        }

        choices.put(unique, destination);
        icons.put(unique, icon);
    }

    /** The rows keep the order they were given in, each with the icon of what it is in front. */
    private static final class DestinationList extends UIStringList
    {
        private final Map<String, Icon> icons;

        private DestinationList(Map<String, Icon> icons, Consumer<List<String>> callback)
        {
            super(callback);

            this.icons = icons;
        }

        @Override
        protected boolean sortElements()
        {
            return false;
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            Icon icon = this.icons.get(element);
            int h = this.scroll.scrollItemSize;

            if (icon != null)
            {
                context.batcher.icon(icon, hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.8F), x + 2, y + (h - 16) / 2);
            }

            context.batcher.textShadow(element, x + 22, y + (h - context.batcher.getFont().getHeight()) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
        }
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
