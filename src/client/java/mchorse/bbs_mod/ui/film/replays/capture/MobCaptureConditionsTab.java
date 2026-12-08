package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.DoubleConsumer;

/** The Conditions tab of the mob capture overlay: the area to look at and what is recorded with the mobs. */
final class MobCaptureConditionsTab
{
    private MobCaptureConditionsTab()
    {}

    /** Fills the pane; {@code areaChanged} runs when something that changes the entities found is edited. */
    static void fill(UIScrollView pane, MobCaptureSetup setup, Runnable areaChanged)
    {
        pane.removeAll();

        UITrackpad radius = new UITrackpad((v) ->
        {
            setup.areaSize = v;
            areaChanged.run();
        }).limit(CaptureConditions.MIN_SIZE, CaptureConditions.MAX_SIZE);

        radius.setValue(setup.areaSize);

        UIToggle height = new UIToggle(UIKeys.FILM_MOB_CAPTURE_INCLUDE_HEIGHT, setup.includeHeight, (b) ->
        {
            setup.includeHeight = b.getValue();
            areaChanged.run();
        });

        height.tooltip(UIKeys.FILM_MOB_CAPTURE_INCLUDE_HEIGHT_TOOLTIP);

        UIToggle player = new UIToggle(UIKeys.FILM_MOB_CAPTURE_ORIGIN_PLAYER, setup.usePlayerOrigin, (b) ->
        {
            setup.usePlayerOrigin = b.getValue();
            areaChanged.run();
        });
        UITrackpad x = coordinate(setup.originX, (v) -> setup.originX = v, areaChanged);
        UITrackpad y = coordinate(setup.originY, (v) -> setup.originY = v, areaChanged);
        UITrackpad z = coordinate(setup.originZ, (v) -> setup.originZ = v, areaChanged);
        UIToggle sounds = new UIToggle(UIKeys.FILM_MOB_CAPTURE_RECORD_SOUNDS, setup.recordSounds, (b) -> setup.recordSounds = b.getValue());

        UIToggle players = new UIToggle(UIKeys.FILM_MOB_CAPTURE_PLAYERS, setup.capturePlayers, (b) ->
        {
            setup.capturePlayers = b.getValue();
            areaChanged.run();
        });
        UIToggle nametags = new UIToggle(UIKeys.FILM_MOB_CAPTURE_PLAYER_NAMETAGS, setup.playerNametags, (b) -> setup.playerNametags = b.getValue());
        UIToggle models = new UIToggle(UIKeys.FILM_MOB_CAPTURE_PLAYER_MODELS, setup.playerModelForms, (b) -> setup.playerModelForms = b.getValue());

        players.tooltip(UIKeys.FILM_MOB_CAPTURE_PLAYERS_TOOLTIP);
        nametags.tooltip(UIKeys.FILM_MOB_CAPTURE_PLAYER_NAMETAGS_TOOLTIP);
        models.tooltip(UIKeys.FILM_MOB_CAPTURE_PLAYER_MODELS_TOOLTIP);

        pane.add(
            UI.label(UIKeys.FILM_MOB_CAPTURE_RADIUS), radius,
            height,
            player, UI.row(x, y, z),
            players, nametags, models,
            sounds
        );
    }

    private static UITrackpad coordinate(double value, DoubleConsumer set, Runnable changed)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            set.accept(v);
            changed.run();
        });

        trackpad.setValue(value);

        return trackpad;
    }
}
