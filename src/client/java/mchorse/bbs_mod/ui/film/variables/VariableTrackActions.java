package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.BBSSettings;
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

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;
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
    private final Supplier<List<String>> texts;

    VariableTrackActions(Supplier<UIContext> context, Supplier<List<String>> texts)
    {
        this.context = context;
        this.texts = texts;
    }

    /**
     * Asks for a name and adds a track of that kind with a first key at tick 0, so there is something to see and drag.
     *
     * @param group the group the track is created in, or {@code ""} to leave it at the root of the timeline
     */
    void add(VariableTracks store, VariableKind kind, String group)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FILM_VARIABLES_NEW_TITLE,
            UIKeys.FILM_VARIABLES_NAME_MESSAGE,
            (text) -> this.create(store, kind, text.trim(), group)
        );

        prompt.text.setText(suggest(store));
        UIOverlay.addOverlay(this.context.get(), prompt);
    }

    /** Asks for a name and adds an empty group of variables. */
    void addGroup(VariableTracks store)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FILM_VARIABLES_ADD_GROUP,
            UIKeys.FILM_VARIABLES_GROUP_NAME_MESSAGE,
            (text) ->
            {
                String name = text.trim();

                if (!name.isEmpty() && !store.addGroup(name))
                {
                    this.context.get().notifyError(UIKeys.FILM_VARIABLES_GROUP_NAME_TAKEN);
                }
            }
        );

        UIOverlay.addOverlay(this.context.get(), prompt);
    }

    /** @param shown the name the row shows now */
    void renameGroup(VariableTracks store, String group, String shown)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FILM_VARIABLES_RENAME_GROUP,
            UIKeys.FILM_VARIABLES_GROUP_NAME_MESSAGE,
            (text) ->
            {
                String name = text.trim();

                if (!name.isEmpty() && !name.equals(group) && !store.renameGroup(group, name))
                {
                    this.context.get().notifyError(UIKeys.FILM_VARIABLES_GROUP_NAME_TAKEN);
                }
            }
        );

        prompt.text.setText(shown);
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

    /**
     * Removes a group. With the setting on, its variables are deleted with it, after asking when it has any; with it off they go
     * back to the root of the timeline.
     */
    void removeGroup(VariableTracks store, VariableScope scope, String group)
    {
        List<VariableTrack> tracks = store.groupTracks(group);

        if (tracks.isEmpty() || !BBSSettings.variablesRemoveGroupDeletesVariables.get())
        {
            store.removeGroup(group, false);

            return;
        }

        int references = 0;

        for (VariableTrack track : tracks)
        {
            references += this.references(scope, track);
        }

        UIConfirmOverlayPanel confirm = new UIConfirmOverlayPanel(
            UIKeys.FILM_VARIABLES_REMOVE_GROUP,
            UIKeys.FILM_VARIABLES_REMOVE_GROUP_MESSAGE.format(tracks.size(), references),
            (ok) ->
            {
                if (ok)
                {
                    store.removeGroup(group, true);
                }
            }
        );

        UIOverlay.addOverlay(this.context.get(), confirm);
    }

    /** Opens the same color picker the other color fields use, at the mouse; the track follows it as it moves. */
    void color(VariableTrack track)
    {
        this.pickColor(track.color.get(), (color) -> track.color.set(color));
    }

    /** The same picker for a group; a group with the automatic color starts from the one it shows. */
    void colorGroup(VariableTracks store, String group, int shown)
    {
        this.pickColor(shown, (color) -> store.setGroupColor(group, color));
    }

    private void pickColor(int current, IntConsumer apply)
    {
        UIContext context = this.context.get();
        UIColorPicker picker = new UIColorPicker((color) -> apply.accept(color & Colors.RGB));

        picker.wh(PICKER_WIDTH, PICKER_HEIGHT);
        picker.setColor(Colors.A100 | current);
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

    private void create(VariableTracks store, VariableKind kind, String name, String group)
    {
        if (!this.valid(store, null, name))
        {
            return;
        }

        VariableTrack track = store.addTrack(name, VariableTrack.randomColor(ThreadLocalRandom.current()), kind, group);

        if (track == null)
        {
            return;
        }

        switch (track.getKind())
        {
            case INT:
                track.intKeyframes.insert(0F, 0);
                break;
            case BOOL:
                track.boolKeyframes.insert(0F, false);
                break;
            default:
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
        return VariableReferences.count(scope.formulaName(track.getName()), this.texts.get());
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
