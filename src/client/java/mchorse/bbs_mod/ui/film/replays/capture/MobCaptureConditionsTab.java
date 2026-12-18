package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * The Conditions tab of the mob capture window: how far the search goes and from where, whether
 * the height counts, and what is done with players and with sounds. A change of the area
 * searches again; the others only change the setup.
 */
final class MobCaptureConditionsTab extends UIElement
{
    private static final int FIELD_HEIGHT = 20;
    private static final int COORD_WIDTH = 70;

    private final MobCaptureSetup setup;
    private final Runnable areaChanged;
    private final Runnable settingChanged;

    private final UITrackpad radius;
    private final UIToggle includeHeight;
    private final UIButton originMode;
    private final UITrackpad originX;
    private final UITrackpad originY;
    private final UITrackpad originZ;

    MobCaptureConditionsTab(MobCaptureSetup setup, Runnable areaChanged, Runnable settingChanged)
    {
        this.setup = setup;
        this.areaChanged = areaChanged;
        this.settingChanged = settingChanged;

        UILabel title = MobCaptureEntitiesTab.sectionLabel(UIKeys.FILM_MOB_CAPTURE_SECTION_CONDITIONS);

        title.relative(this).x(0).y(0).w(1F).h(14);

        this.radius = new UITrackpad((v) ->
        {
            this.setup.areaSize = v;
            this.areaChanged.run();
        });
        this.radius.limit(CaptureConditions.MIN_SIZE, CaptureConditions.MAX_SIZE).integer().increment(4D).values(16D, 4D, 32D);
        this.radius.setValue(setup.areaSize);
        this.radius.w(1F).h(FIELD_HEIGHT);

        this.includeHeight = toggle(UIKeys.FILM_MOB_CAPTURE_INCLUDE_HEIGHT, setup.includeHeight, UIKeys.FILM_MOB_CAPTURE_INCLUDE_HEIGHT_TOOLTIP, (value) ->
        {
            this.setup.includeHeight = value;
            this.updateOriginFields();
            this.areaChanged.run();
        });

        this.originMode = new UIButton(UIKeys.FILM_MOB_CAPTURE_ORIGIN_PLAYER, (b) ->
        {
            this.setup.usePlayerOrigin = !this.setup.usePlayerOrigin;
            this.updateOriginMode();
            this.areaChanged.run();
        });
        this.originMode.tooltip(UIKeys.FILM_MOB_CAPTURE_ORIGIN_TOOLTIP);
        this.originMode.w(1F).h(FIELD_HEIGHT);

        this.originX = coordinate(UIKeys.GENERAL_X, (v) -> this.setup.originX = v);
        this.originY = coordinate(UIKeys.GENERAL_Y, (v) -> this.setup.originY = v);
        this.originZ = coordinate(UIKeys.GENERAL_Z, (v) -> this.setup.originZ = v);

        UIElement coords = UI.row(6, 0, FIELD_HEIGHT, this.originX, this.originY, this.originZ);

        coords.w(1F);

        UITextbox particleTypes = new UITextbox(256, (text) ->
        {
            this.setup.worldParticleTypes = text;
            this.settingChanged.run();
        });

        particleTypes.setText(setup.worldParticleTypes);
        particleTypes.tooltip(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_TOOLTIP);
        particleTypes.w(1F).h(FIELD_HEIGHT);

        UIButton excludedKeys = new UIButton(UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS, (b) -> this.openExcludedKeys());

        excludedKeys.tooltip(UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS_TOOLTIP);
        excludedKeys.w(1F).h(FIELD_HEIGHT);

        UIScrollView scroll = UI.scrollView(8, 4,
            UI.label(UIKeys.FILM_MOB_CAPTURE_RADIUS).w(1F).h(14), this.radius,
            this.includeHeight,
            UI.label(UIKeys.FILM_MOB_CAPTURE_ORIGIN).w(1F).h(14), this.originMode, coords,
            toggle(UIKeys.FILM_MOB_CAPTURE_PLAYERS, setup.capturePlayers, UIKeys.FILM_MOB_CAPTURE_PLAYERS_TOOLTIP, (value) ->
            {
                this.setup.capturePlayers = value;
                this.areaChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_PLAYER_NAMETAGS, setup.playerNametags, UIKeys.FILM_MOB_CAPTURE_PLAYER_NAMETAGS_TOOLTIP, (value) ->
            {
                this.setup.playerNametags = value;
                this.settingChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_PLAYER_MODELS, setup.playerModelForms, UIKeys.FILM_MOB_CAPTURE_PLAYER_MODELS_TOOLTIP, (value) ->
            {
                this.setup.playerModelForms = value;
                this.areaChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_SOUNDS, setup.recordSounds, UIKeys.FILM_MOB_CAPTURE_RECORD_SOUNDS_TOOLTIP, (value) ->
            {
                this.setup.recordSounds = value;
                this.settingChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_ROPES, setup.recordRopes, UIKeys.FILM_MOB_CAPTURE_RECORD_ROPES_TOOLTIP, (value) ->
            {
                this.setup.recordRopes = value;
                this.settingChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_ORBS, setup.recordOrbs, UIKeys.FILM_MOB_CAPTURE_RECORD_ORBS_TOOLTIP, (value) ->
            {
                this.setup.recordOrbs = value;
                this.settingChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_PARTICLE_EFFECTS, setup.recordParticleEffects, UIKeys.FILM_MOB_CAPTURE_RECORD_PARTICLE_EFFECTS_TOOLTIP, (value) ->
            {
                this.setup.recordParticleEffects = value;
                this.settingChanged.run();
            }),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_WORLD_PARTICLES, setup.recordWorldParticles, UIKeys.FILM_MOB_CAPTURE_RECORD_WORLD_PARTICLES_TOOLTIP, (value) ->
            {
                this.setup.recordWorldParticles = value;
                this.settingChanged.run();
            }),
            UI.label(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES).w(1F).h(14), particleTypes,
            excludedKeys
        );

        scroll.relative(this).x(0).y(18).w(1F).h(1F, -18);
        this.add(title, scroll);
        this.updateOriginMode();
    }

    private void openExcludedKeys()
    {
        UIExcludedKeysOverlayPanel panel = new UIExcludedKeysOverlayPanel(this.setup.excludedNbtKeys, (keys) ->
        {
            this.setup.excludedNbtKeys.clear();
            this.setup.excludedNbtKeys.addAll(keys);
            this.settingChanged.run();
        });

        UIOverlay.addOverlay(this.getContext(), panel, 260, 300);
    }

    /** Puts the numbers of the setup in the fields: the origin follows the player while it is the origin. */
    void syncFields()
    {
        this.originX.setValue(this.setup.originX);
        this.originY.setValue(this.setup.originY);
        this.originZ.setValue(this.setup.originZ);
    }

    private void updateOriginMode()
    {
        this.originMode.label = this.setup.usePlayerOrigin ? UIKeys.FILM_MOB_CAPTURE_ORIGIN_PLAYER : UIKeys.FILM_MOB_CAPTURE_ORIGIN_COORDS;
        this.updateOriginFields();
        this.syncFields();
    }

    /** The coordinates can be typed only when they are the origin; the height only when it counts. */
    private void updateOriginFields()
    {
        boolean typed = !this.setup.usePlayerOrigin;

        this.originX.setEnabled(typed);
        this.originY.setEnabled(typed && this.setup.includeHeight);
        this.originZ.setEnabled(typed);
    }

    private UITrackpad coordinate(IKey name, DoubleConsumer set)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            set.accept(v);
            this.areaChanged.run();
        });

        trackpad.tooltip(name);
        trackpad.w(COORD_WIDTH).h(FIELD_HEIGHT);

        return trackpad;
    }

    private static UIToggle toggle(IKey label, boolean value, IKey tooltip, Consumer<Boolean> set)
    {
        UIToggle toggle = new UIToggle(label, value, (b) -> set.accept(b.getValue()));

        toggle.tooltip(tooltip);
        toggle.w(1F).h(FIELD_HEIGHT);

        return toggle;
    }
}
