package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.ui.TransparentFormat;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.settings.values.ui.VideoQuality;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class UIVideoSettingsEditor extends UIElement
{
    private ValueVideoSettings value;

    private UIDropdown quality;
    private UITextbox arguments;
    private UITextbox argumentsAudio;
    private UIToggle audio;
    private UIToggle gameAudio;
    private UIIcon flip;
    private UITrackpad width;
    private UITrackpad height;
    private UIToggle panorama;
    private UIToggle transparent;
    private UIDropdown transparentFormat;
    private UIToggle transparentTerrain;
    private UIToggle transparentEntities;
    private UIToggle transparentPlayers;
    private UIToggle transparentParticles;
    private UIToggle transparentModelBlocks;
    private UITrackpad frameRate;
    private UITrackpad motionBlur;
    private UITrackpad heldFrames;
    private UITrackpad delay;
    private UITextbox path;
    private UIToggle openFolderAfterExport;
    private UIToggle playSoundAfterExport;

    public UIVideoSettingsEditor(ValueVideoSettings value)
    {
        this.value = value;
        this.column(5).vertical().stretch().height(20);

        this.quality = new UIDropdown((b) -> this.value.quality.set(b.getValue()));

        for (VideoQuality quality : VideoQuality.values())
        {
            this.quality.addLabel(switch (quality)
            {
                case LIGHT -> UIKeys.VIDEO_SETTINGS_QUALITY_LIGHT;
                case BALANCED -> UIKeys.VIDEO_SETTINGS_QUALITY_BALANCED;
                case HIGH -> UIKeys.VIDEO_SETTINGS_QUALITY_HIGH;
            });
        }

        this.quality.tooltip(UIKeys.VIDEO_SETTINGS_QUALITY_TOOLTIP);
        this.arguments = new UITextbox(1024, (s) -> this.value.arguments.set(s));
        this.argumentsAudio = new UITextbox(1024, (s) -> this.value.argumentsAudio.set(s));
        this.audio = new UIToggle(UIKeys.VIDEO_SETTINGS_AUDIO, (b) -> this.value.audio.set(b.getValue()));
        this.audio.tooltip(UIKeys.VIDEO_SETTINGS_AUDIO_TOOLTIP);
        this.gameAudio = new UIToggle(UIKeys.VIDEO_SETTINGS_GAME_AUDIO, (b) -> this.value.gameAudio.set(b.getValue()));
        this.gameAudio.tooltip(UIKeys.VIDEO_SETTINGS_GAME_AUDIO_TOOLTIP);
        this.flip = new UIIcon(Icons.REFRESH, (b) ->
        {
            int w = this.value.width.get();
            int h = this.value.height.get();

            this.value.width.set(h);
            this.value.height.set(w);

            this.fill();
        });
        this.width = new UITrackpad((v) -> this.value.width.set(v.intValue()));
        this.width.limit(2, 8096, true);
        this.width.tooltip(UIKeys.VIDEO_SETTINGS_WIDTH);
        this.height = new UITrackpad((v) -> this.value.height.set(v.intValue()));
        this.height.limit(2, 8096, true);
        this.height.tooltip(UIKeys.VIDEO_SETTINGS_HEIGHT);
        this.panorama = new UIToggle(UIKeys.VIDEO_SETTINGS_PANORAMA, (b) ->
        {
            this.value.panorama.set(b.getValue());
            this.fill();
        });
        this.panorama.tooltip(UIKeys.VIDEO_SETTINGS_PANORAMA_TOOLTIP);
        this.transparent = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT, (b) ->
        {
            this.value.transparent.set(b.getValue());
            this.fill();
        });
        this.transparent.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_TOOLTIP);
        this.transparentFormat = new UIDropdown((b) -> this.value.transparentFormat.set(b.getValue()));

        for (TransparentFormat format : TransparentFormat.values())
        {
            this.transparentFormat.addLabel(switch (format)
            {
                case MOV -> UIKeys.VIDEO_SETTINGS_TRANSPARENT_MOV;
                case WEBM -> UIKeys.VIDEO_SETTINGS_TRANSPARENT_WEBM;
                case PNG -> UIKeys.VIDEO_SETTINGS_TRANSPARENT_PNG;
            });
        }

        this.transparentFormat.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_FORMAT_TOOLTIP);
        this.transparentTerrain = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT_TERRAIN, (b) -> this.value.transparentTerrain.set(b.getValue()));
        this.transparentTerrain.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_TERRAIN_TOOLTIP);
        this.transparentEntities = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT_ENTITIES, (b) -> this.value.transparentEntities.set(b.getValue()));
        this.transparentEntities.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_ENTITIES_TOOLTIP);
        this.transparentPlayers = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT_PLAYERS, (b) -> this.value.transparentPlayers.set(b.getValue()));
        this.transparentPlayers.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_PLAYERS_TOOLTIP);
        this.transparentParticles = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT_PARTICLES, (b) -> this.value.transparentParticles.set(b.getValue()));
        this.transparentParticles.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_PARTICLES_TOOLTIP);
        this.transparentModelBlocks = new UIToggle(UIKeys.VIDEO_SETTINGS_TRANSPARENT_MODEL_BLOCKS, (b) -> this.value.transparentModelBlocks.set(b.getValue()));
        this.transparentModelBlocks.tooltip(UIKeys.VIDEO_SETTINGS_TRANSPARENT_MODEL_BLOCKS_TOOLTIP);
        this.frameRate = new UITrackpad((v) -> this.value.frameRate.set(v.intValue()));
        this.frameRate.limit(10, 1000, true);
        this.motionBlur = new UITrackpad((v) -> this.value.motionBlur.set(v.intValue()));
        this.motionBlur.limit(this.value.motionBlur.getMin(), this.value.motionBlur.getMax(), true);
        this.motionBlur.tooltip(UIKeys.VIDEO_SETTINGS_MOTION_BLUR_TOOLTIP);
        this.heldFrames = new UITrackpad((v) -> this.value.heldFrames.set(v.intValue()));
        this.heldFrames.limit(this.value.heldFrames.getMin(), this.value.heldFrames.getMax(), true);
        this.heldFrames.tooltip(UIKeys.VIDEO_SETTINGS_HELD_FRAMES_TOOLTIP);
        this.delay = new UITrackpad((v) -> this.value.delay.set(v.floatValue()));
        this.delay.limit(this.value.delay.getMin(), this.value.delay.getMax(), false);
        this.delay.tooltip(UIKeys.VIDEO_SETTINGS_DELAY_TOOLTIP);
        this.path = new UITextbox(1024, (s) -> this.value.path.set(s));
        UIIcon browse = new UIIcon(Icons.FOLDER, (b) ->
        {
            b.setEnabled(false);
            NativeFolderPicker.select(UIKeys.VIDEO_SETTINGS_PATH, BBSRendering.getVideoFolder(), (folder) ->
            {
                b.setEnabled(true);

                if (folder != null)
                {
                    this.value.path.set(folder.getAbsolutePath());
                    this.path.setText(this.value.path.get());
                }
            });
        });
        browse.tooltip(UIKeys.GENERAL_BROWSE_FOLDER);
        this.openFolderAfterExport = new UIToggle(UIKeys.VIDEO_SETTINGS_OPEN_FOLDER_AFTER_EXPORT, (b) -> this.value.openFolderAfterExport.set(b.getValue()));
        this.openFolderAfterExport.tooltip(UIKeys.VIDEO_SETTINGS_OPEN_FOLDER_AFTER_EXPORT_TOOLTIP);
        this.playSoundAfterExport = new UIToggle(UIKeys.VIDEO_SETTINGS_PLAY_SOUND_AFTER_EXPORT, (b) -> this.value.playSoundAfterExport.set(b.getValue()));
        this.playSoundAfterExport.tooltip(UIKeys.VIDEO_SETTINGS_PLAY_SOUND_AFTER_EXPORT_TOOLTIP);

        UIIcon presets = UIResolutionPresets.button(this, this::setPreset);

        this.add(
            UI.label(UIKeys.VIDEO_SETTINGS_QUALITY),
            this.quality,
            UI.labelRow(UI.label(UIKeys.VIDEO_SETTINGS_ARGS), 20, this.createReset(this.value.arguments)),
            this.arguments,
            UI.labelRow(UI.label(UIKeys.VIDEO_SETTINGS_AUDIO_ARGS), 20, this.createReset(this.value.argumentsAudio)),
            this.argumentsAudio, this.audio, this.gameAudio,
            this.openFolderAfterExport,
            this.playSoundAfterExport,
            UI.labelRow(UI.label(UIKeys.VIDEO_SETTINGS_RESOLUTION), 20, presets).marginTop(6),
            UI.row(this.width, this.flip, this.height),
            this.panorama,
            this.transparent,
            this.transparentFormat,
            UI.label(UIKeys.VIDEO_SETTINGS_TRANSPARENT_WORLD).marginTop(6),
            this.transparentTerrain,
            this.transparentEntities,
            this.transparentPlayers,
            this.transparentParticles,
            this.transparentModelBlocks,
            UI.label(UIKeys.VIDEO_SETTINGS_FRAME_RATE).marginTop(6),
            this.frameRate,
            UI.label(UIKeys.VIDEO_SETTINGS_MOTION_BLUR).marginTop(6),
            this.motionBlur,
            UI.label(UIKeys.VIDEO_SETTINGS_HELD_FRAMES).marginTop(6),
            this.heldFrames,
            UI.label(UIKeys.VIDEO_SETTINGS_DELAY).marginTop(6),
            this.delay,
            UI.labelRow(UI.label(UIKeys.VIDEO_SETTINGS_PATH), 20, browse).marginTop(6),
            this.path
        );

        this.fill();
    }

    private UIIcon createReset(ValueString arguments)
    {
        UIIcon reset = new UIIcon(Icons.UNDO, (b) ->
        {
            arguments.reset();
            this.fill();
        });

        reset.tooltip(UIKeys.VALUE_RESET);

        return reset;
    }

    private void setPreset(int w, int h)
    {
        this.value.width.set(w);
        this.value.height.set(h);
        this.value.frameRate.set(60);
        this.fill();
    }

    private void fill()
    {
        boolean transparent = this.value.getTransparentFormat() != null;

        this.quality.setValue(this.value.quality.get());
        this.arguments.setText(this.value.arguments.get());
        this.argumentsAudio.setText(this.value.argumentsAudio.get());
        this.audio.setValue(this.value.audio.get());
        this.gameAudio.setValue(this.value.gameAudio.get());
        this.width.setValue(this.value.width.get());
        this.height.setValue(this.value.height.get());
        /* A 360° video is always half as high as it is wide */
        this.height.setEnabled(!this.value.panorama.get());
        this.flip.setEnabled(!this.value.panorama.get());
        this.panorama.setValue(this.value.panorama.get());
        this.transparent.setEnabled(!this.value.panorama.get());
        this.transparent.setValue(this.value.transparent.get());
        this.transparentFormat.setEnabled(transparent);
        this.transparentFormat.setValue(this.value.transparentFormat.get());
        this.transparentTerrain.setEnabled(transparent);
        this.transparentTerrain.setValue(this.value.transparentTerrain.get());
        this.transparentEntities.setEnabled(transparent);
        this.transparentEntities.setValue(this.value.transparentEntities.get());
        this.transparentPlayers.setEnabled(transparent);
        this.transparentPlayers.setValue(this.value.transparentPlayers.get());
        this.transparentParticles.setEnabled(transparent);
        this.transparentParticles.setValue(this.value.transparentParticles.get());
        this.transparentModelBlocks.setEnabled(transparent);
        this.transparentModelBlocks.setValue(this.value.transparentModelBlocks.get());
        /* A transparent video has arguments of its own */
        this.arguments.setEnabled(!transparent);
        this.argumentsAudio.setEnabled(!transparent);
        this.frameRate.setValue(this.value.frameRate.get());
        this.motionBlur.setValue(this.value.motionBlur.get());
        this.heldFrames.setValue(this.value.heldFrames.get());
        this.delay.setValue(this.value.delay.get());
        this.path.setText(this.value.path.get());
        this.openFolderAfterExport.setValue(this.value.openFolderAfterExport.get());
        this.playSoundAfterExport.setValue(this.value.playSoundAfterExport.get());
    }
}
