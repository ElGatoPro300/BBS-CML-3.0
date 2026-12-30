package mchorse.bbs_mod;

import mchorse.bbs_mod.api.adapter.AddonLoader;
import mchorse.bbs_mod.api.client.events.RegisterClientCameraClipsEvent;
import mchorse.bbs_mod.api.client.events.RegisterClipPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterClipRenderersEvent;
import mchorse.bbs_mod.api.client.events.RegisterFilmInterfaceEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormEditorsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormRenderersEvent;
import mchorse.bbs_mod.api.client.events.RegisterImportersEvent;
import mchorse.bbs_mod.api.client.events.RegisterKeyframeEditorsEvent;
import mchorse.bbs_mod.api.client.events.RegisterPreviewOverlaysEvent;
import mchorse.bbs_mod.api.client.events.RegisterTrackPresentationEvent;
import mchorse.bbs_mod.api.client.events.RegisterValueWidgetsEvent;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.effects.EffectsClientClip;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.CurveClientClip;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.camera.clips.misc.TrackerClientClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BlockPickerClient;
import mchorse.bbs_mod.client.hud.BossBarTracks;
import mchorse.bbs_mod.client.hud.HotbarTracks;
import mchorse.bbs_mod.client.hud.SubtitleTracks;
import mchorse.bbs_mod.client.level.WorldControlHelper;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.structurepicker.StructurePickerClient;
import mchorse.bbs_mod.collab.values.CollabKeyframeSettingsUi;
import mchorse.bbs_mod.discord.DiscordPresenceManager;
import mchorse.bbs_mod.mcp.server.McpServerManager;
import mchorse.bbs_mod.mcp.ui.McpSettingsUi;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ui.UIValueMap;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.text.TextStyleTracks;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import java.util.List;

/**
 * Registers client setting modes/callbacks, client camera clips, UI factories,
 * track presentations, and default asset directories during client initialization.
 */
final class ClientSettingsBootstrap
{
    private ClientSettingsBootstrap()
    {}

    static void setupSettingsAndRegistries(TrackPresentationRegistry trackPresentations)
    {
        BlockPickerClient.register();
        StructurePickerClient.register();
        BBSSettings.discordPresence.postCallback((v, f) -> DiscordPresenceManager.INSTANCE.onSettingsChanged());
        BBSSettings.discordApplicationId.postCallback((v, f) -> DiscordPresenceManager.INSTANCE.onSettingsChanged());
        BBSSettings.mcpEnabled.postCallback((v, f) -> McpServerManager.INSTANCE.onSettingsChanged());
        BBSSettings.mcpPort.postCallback((v, f) -> McpServerManager.INSTANCE.onSettingsChanged());
        McpSettingsUi.register();
        BBSSettings.language.postCallback((v, f) -> BBSModClient.reloadLanguage(BBSModClient.getLanguageKey()));
        BBSSettings.worldGammaOverride.postCallback((v, f) -> WorldControlHelper.applyGammaSettings());
        BBSSettings.worldGammaPercent.postCallback((v, f) -> WorldControlHelper.applyGammaSettings());
        BBSSettings.dynamicLightsMode.postCallback((v, f) -> BBSDynamicLights.onSettingsChanged());
        BBSSettings.dynamicLightsHeldItems.postCallback((v, f) -> BBSDynamicLights.onSettingsChanged());
        WorldControlHelper.applyGammaSettings();
        BBSSettings.shaderShadowDither.postCallback((v, f) ->
        {
            if (BBSRendering.isIrisPresent())
            {
                IrisUtils.reloadShaders();
            }
        });
        BBSSettings.editorDisplayTime.postCallback((v, f) ->
        {
            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

            if (dashboard != null && dashboard.getPanels().panel instanceof UIFilmPanel panel)
            {
                panel.fillData();
            }
        });

        BBSSettings.backgroundStyle.modes(
            UIKeys.CONFIG_BACKGROUND_STYLE_AURORA,
            UIKeys.CONFIG_BACKGROUND_STYLE_OCEAN,
            UIKeys.CONFIG_BACKGROUND_STYLE_GRADIENT,
            UIKeys.CONFIG_BACKGROUND_STYLE_IMAGE,
            UIKeys.CONFIG_BACKGROUND_STYLE_SOLID,
            UIKeys.CONFIG_BACKGROUND_STYLE_WORLD
        );

        BBSSettings.backgroundImageFit.modes(
            UIKeys.CONFIG_BACKGROUND_FIT_COVER,
            UIKeys.CONFIG_BACKGROUND_FIT_CONTAIN,
            UIKeys.CONFIG_BACKGROUND_FIT_STRETCH,
            UIKeys.CONFIG_BACKGROUND_FIT_TILE
        );

        BBSSettings.editorDisplayTime.modes(
            UIKeys.CONFIG_EDITOR_DISPLAY_TIME_TICKS,
            UIKeys.CONFIG_EDITOR_DISPLAY_TIME_SECONDS,
            UIKeys.CONFIG_EDITOR_DISPLAY_TIME_FRAMES
        );

        BBSSettings.replayContextOptions.modes(
            UIKeys.CONFIG_GENERAL_COMPACTED_OPTIONS_DEFAULT,
            UIKeys.CONFIG_GENERAL_COMPACTED_OPTIONS_SEPARATED,
            UIKeys.CONFIG_GENERAL_COMPACTED_OPTIONS_COMPACTED
        );

        BBSSettings.replayHudPosition.modes(
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_LEFT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_RIGHT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_LEFT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_RIGHT
        );

        BBSSettings.editorImportMode.modes(
            UIKeys.CONFIG_EDITOR_IMPORT_MODE_SAFE,
            UIKeys.CONFIG_EDITOR_IMPORT_MODE_ORIGINAL
        );

        BBSSettings.tooltipStyle.modes(
            UIKeys.ENGINE_TOOLTIP_STYLE_LIGHT,
            UIKeys.ENGINE_TOOLTIP_STYLE_DARK
        );

        BBSSettings.taskBarPosition.modes(
            UIKeys.ENGINE_TASK_BAR_BOTTOM,
            UIKeys.ENGINE_TASK_BAR_LEFT,
            UIKeys.ENGINE_TASK_BAR_RIGHT,
            UIKeys.ENGINE_TASK_BAR_TOP
        );

        BBSSettings.keystrokeMode.modes(
            UIKeys.ENGINE_KEYSTROKES_POSITION_AUTO,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_LEFT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_RIGHT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_RIGHT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_LEFT
        );

        BBSSettings.framebufferPbrFormatFallback.modes(
            UIKeys.CONFIG_MODIFIERS_FRAMEBUFFER_PBR_FORMAT_FALLBACK_LABPBR,
            UIKeys.CONFIG_MODIFIERS_FRAMEBUFFER_PBR_FORMAT_FALLBACK_SEUS
        );

        BBSSettings.rotate3dSphereMode.modes(
            UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_TRACKBALL,
            UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_ARCBALL
        );

        BBSSettings.gizmoDefaultMode.modes(
            UIKeys.FILM_GIZMO_MOVE,
            UIKeys.FILM_GIZMO_SCALE,
            UIKeys.FILM_GIZMO_ROTATE,
            UIKeys.FILM_GIZMO_COMBINED,
            UIKeys.FILM_GIZMO_TOP
        );

        BBSSettings.gizmoStyle.modes(
            UIKeys.CONFIG_GIZMOS_GIZMO_STYLE_1,
            UIKeys.CONFIG_GIZMOS_GIZMO_STYLE_2,
            UIKeys.CONFIG_GIZMOS_GIZMO_STYLE_3
        );

        BBSSettings.dynamicLightsMode.modes(
            UIKeys.CONFIG_DYNAMIC_LIGHTS_MODE_OFF,
            UIKeys.CONFIG_DYNAMIC_LIGHTS_MODE_FAST,
            UIKeys.CONFIG_DYNAMIC_LIGHTS_MODE_FANCY,
            UIKeys.CONFIG_DYNAMIC_LIGHTS_MODE_REALTIME
        );

        UIKeys.C_KEYBIND_CATGORIES.load(KeyCombo.getCategoryKeys());
        UIKeys.C_KEYBIND_CATGORIES_TOOLTIP.load(KeyCombo.getCategoryKeys());

        /* Replace audio clip with client version that plays audio */
        BBSMod.getFactoryCameraClips()
            .register(Link.bbs("audio"), AudioClientClip.class, new ClipFactoryData(Icons.SOUND, 0xffc825))
            .register(Link.bbs("tracker"), TrackerClientClip.class, new ClipFactoryData(Icons.USER, 0x4cedfc))
            .register(Link.bbs("pov"), PovCameraClientClip.class, new ClipFactoryData(Icons.VISIBLE, 0x4cedfc))
            .register(Link.bbs("curve"), CurveClientClip.class, new ClipFactoryData(Icons.ARC, 0xff1493))
            .register(Link.bbs("video"), VideoClientClip.class, new ClipFactoryData(Icons.VIDEO_CAMERA, 0xd21f3c))
            .register(Link.bbs("effects"), EffectsClientClip.class, new ClipFactoryData(Icons.FADING, 0x8a2be2));

        BBSMod.events.post(new RegisterClientCameraClipsEvent(BBSMod.getFactoryCameraClips()));

        UIClip.setup();
        UIKeyframeFactory.setup();
        UIValueMap.setup();
        CollabKeyframeSettingsUi.register();

        BBSMod.events.post(new RegisterFormRenderersEvent());
        BBSMod.events.post(new RegisterFormEditorsEvent());
        BBSMod.events.post(new RegisterFormPanelsEvent());
        BBSMod.events.post(new RegisterClipPanelsEvent());
        BBSMod.events.post(new RegisterKeyframeEditorsEvent());
        BBSMod.events.post(new RegisterClipRenderersEvent());
        BBSMod.events.post(new RegisterValueWidgetsEvent());
        BBSMod.events.post(new RegisterPreviewOverlaysEvent());
        BBSMod.events.post(new RegisterFilmInterfaceEvent());
        BBSMod.events.post(new RegisterImportersEvent());
        HotbarTracks.register(trackPresentations);
        BossBarTracks.register(trackPresentations);
        SubtitleTracks.register(trackPresentations);
        TextStyleTracks.register(trackPresentations);
        BBSMod.events.post(new RegisterTrackPresentationEvent(trackPresentations));
        AddonLoader.validatePresentations(trackPresentations);
    }

    static void ensureDefaultAssetFolders()
    {
        BBSMod.getAudioFolder().mkdirs();
        BBSMod.getAssetsPath("textures").mkdirs();

        for (String path : List.of("alex", "alex_simple", "steve", "steve_simple"))
        {
            BBSMod.getAssetsPath("models/emoticons/" + path + "/").mkdirs();
        }

        for (String path : List.of("alex", "alex_bends", "eyes", "eyes_1px", "steve", "steve_bends"))
        {
            BBSMod.getAssetsPath("models/player/" + path + "/").mkdirs();
        }
    }
}
