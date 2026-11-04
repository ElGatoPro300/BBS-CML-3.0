package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.variables.VariableKind;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTrackNames;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPicker;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

/**
 * What the Variables panel does to a track: create, rename (with the warning that formulas are not rewritten), remove, change
 * the color and copy the formula name. One instance per panel; the store and the scope are given by the call because the panel
 * switches between the two.
 */
final class VariableTrackActions
{
    private static final int PICKER_WIDTH = 200;
    private static final int PICKER_HEIGHT = 85;

    private final Supplier<UIContext> context;
    private final Supplier<Film> film;

    VariableTrackActions(Supplier<UIContext> context, Supplier<Film> film)
    {
        this.context = context;
        this.film = film;
    }

    /** Asks for a name and adds a track of that kind with a first key at tick 0, so there is something to see and drag. */
    void add(VariableTracks store, VariableKind kind)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FILM_VARIABLES_NEW_TITLE,
            UIKeys.FILM_VARIABLES_NAME_MESSAGE,
            (text) -> this.create(store, kind, text.trim())
        );

        prompt.text.setText(suggest(store));
        UIOverlay.addOverlay(this.context.get(), prompt);
    }

    void rename(VariableTracks store, VariableScope scope, VariableTrack track)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FILM_VARIABLES_RENAME_TITLE,
            UIKeys.FILM_VARIABLES_RENAME_MESSAGE.format(this.references(scope, track)),
            (text) -> this.applyRename(store, track, text.trim())
        );

        prompt.text.setText(track.getName());
        UIOverlay.addOverlay(this.context.get(), prompt);
    }

    void remove(VariableTracks store, VariableScope scope, VariableTrack track)
    {
        UIConfirmOverlayPanel confirm = new UIConfirmOverlayPanel(
            UIKeys.FILM_VARIABLES_REMOVE,
            UIKeys.FILM_VARIABLES_REMOVE_MESSAGE.format(this.references(scope, track)),
            (ok) ->
            {
                if (ok)
                {
                    store.removeTrack(track);
                }
            }
        );

        UIOverlay.addOverlay(this.context.get(), confirm);
    }

    /** Opens the same color picker the other color fields use, at the mouse; the track follows it as it moves. */
    void color(VariableTrack track)
    {
        UIContext context = this.context.get();
        UIColorPicker picker = new UIColorPicker((color) -> track.color.set(color & Colors.RGB));

        picker.wh(PICKER_WIDTH, PICKER_HEIGHT);
        picker.setColor(Colors.A100 | track.color.get());
        context.menu.overlay.add(picker);
        picker.setup(context.globalX(context.mouseX), context.globalY(context.mouseY));
        picker.bounds(context.menu.main, 2);
        picker.resize();
    }

    /** Puts the name formulas use ({@code bbs.global.speed}) on the clipboard. */
    void copyName(VariableScope scope, VariableTrack track)
    {
        Window.setClipboard(scope.formulaName(track.getName()));
    }

    private void create(VariableTracks store, VariableKind kind, String name)
    {
        if (!this.valid(store, null, name))
        {
            return;
        }

        VariableTrack track = store.addTrack(name, kind);

        if (track == null)
        {
            return;
        }

        if (track.isInt())
        {
            track.intKeyframes.insert(0F, 0);
        }
        else
        {
            track.keyframes.insert(0F, 0D);
        }
    }

    private void applyRename(VariableTracks store, VariableTrack track, String name)
    {
        if (!name.equals(track.getName()) && this.valid(store, track, name))
        {
            store.rename(track, name);
        }
    }

    /** Whether a name can be given; tells the author why when it cannot. */
    private boolean valid(VariableTracks store, VariableTrack except, String name)
    {
        VariableTrackNames.Result result = store.check(name, except);

        if (result == VariableTrackNames.Result.OK)
        {
            return true;
        }

        IKey message = result == VariableTrackNames.Result.DUPLICATE ? UIKeys.FILM_VARIABLES_NAME_TAKEN : UIKeys.FILM_VARIABLES_NAME_INVALID;

        this.context.get().notifyError(message);

        return false;
    }

    private int references(VariableScope scope, VariableTrack track)
    {
        return VariableReferences.count(scope.formulaName(track.getName()), VariableReferences.texts(this.film.get()));
    }

    /** The first free {@code variable}, {@code variable_2}, {@code variable_3}... */
    private static String suggest(VariableTracks store)
    {
        String name = "variable";

        for (int i = 2; store.check(name, null) != VariableTrackNames.Result.OK && i < 1000; i++)
        {
            name = "variable_" + i;
        }

        return name;
    }
}
