package mchorse.bbs_mod;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.api.AddonContext;
import mchorse.bbs_mod.api.adapter.AddonLoader;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.api.client.events.RegisterClientSettingsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormSectionsEvent;
import mchorse.bbs_mod.api.client.events.RegisterKeybindsEvent;
import mchorse.bbs_mod.api.client.events.RegisterL10nEvent;
import mchorse.bbs_mod.api.client.events.RegisterModelLoadersEvent;
import mchorse.bbs_mod.api.client.events.RegisterMorphTransportsEvent;
import mchorse.bbs_mod.api.client.multiplayer.ClientMorphApi;
import mchorse.bbs_mod.api.client.multiplayer.ClientSessionApi;
import mchorse.bbs_mod.api.events.AddonShutdownEvent;
import mchorse.bbs_mod.api.events.ModelBlockPickCallback;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.audio.SoundManager;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.font.BBSFontManager;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.render.SolidFeaturesStage;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.GunProjectileEntityRenderer;
import mchorse.bbs_mod.client.renderer.item.GunItemRenderer;
import mchorse.bbs_mod.client.renderer.item.ModelBlockItemRenderer;
import mchorse.bbs_mod.client.rendering.shadow.ShadowCasters;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.collab.locks.ModelBlockPickGuard;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.discord.DiscordPresenceManager;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.FollowingSoundInstance;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;
import mchorse.bbs_mod.film.capture.EntityCaptureMemory;
import mchorse.bbs_mod.film.converter.io.GradualFilmConverter;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.renderers.fluid.FluidLiveManager;
import mchorse.bbs_mod.graphics.FramebufferManager;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.items.GunZoom;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.mcp.server.McpServerManager;
import mchorse.bbs_mod.mixin.client.SpecialModelTypesAccessor;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.particles.ParticleManager;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.URLError;
import mchorse.bbs_mod.resources.packs.URLRepository;
import mchorse.bbs_mod.resources.packs.URLSourcePack;
import mchorse.bbs_mod.resources.packs.URLTextureErrorCallback;
import mchorse.bbs_mod.selectors.EntitySelectors;
import mchorse.bbs_mod.settings.SettingsThread;
import mchorse.bbs_mod.text.RtlFontManager;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.addons.AddonIconSourcePack;
import mchorse.bbs_mod.ui.film.replays.overlays.UIQuickReplayOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.framework.input.GamepadInput;
import mchorse.bbs_mod.ui.framework.input.PenInput;
import mchorse.bbs_mod.ui.framework.input.TouchInput;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeybindSettings;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.resources.MinecraftSourcePack;
import mchorse.bbs_mod.video.VideoManager;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import java.io.File;
import java.util.Collections;

public class BBSModClient implements ClientModInitializer
{
    private static final TrackPresentationRegistry trackPresentations = new TrackPresentationRegistry();

    private static TextureManager textures;
    private static final SoftTransparency softTransparency = new SoftTransparency();
    private static final ShadowCasters shadowCasters = new ShadowCasters();
    private static final FluidLiveManager liveFluids = new FluidLiveManager();
    private static final DetachedWindowManager windows = new DetachedWindowManager();
    private static final GamepadInput gamepad = new GamepadInput();
    private static final TouchInput touch = new TouchInput();
    private static final PenInput pen = new PenInput();
    private static final ClientVideoExportController videoExport = new ClientVideoExportController();
    private static final GradualFilmConverter filmConverter = new GradualFilmConverter();
    private static FramebufferManager framebuffers;
    private static SoundManager sounds;
    private static VideoManager videos;
    private static BBSFontManager fonts;
    private static L10n l10n;

    private static ModelManager models;
    private static FormCategories formCategories;
    private static ScreenshotRecorder screenshotRecorder;
    private static VideoRecorder videoRecorder;
    private static EntitySelectors selectors;
    private static ParticleManager particles;

    public static final KeyMapping.Category BBS_KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "main"));

    private static KeyMapping keyDashboard;
    private static KeyMapping keyItemEditor;
    private static KeyMapping keyPlayFilm;
    private static KeyMapping keyPauseFilm;
    private static KeyMapping keyRecordReplay;
    private static KeyMapping keyRecordVideo;
    private static KeyMapping keyPlayFilmAndRecord;
    private static KeyMapping keyOpenReplays;
    private static KeyMapping keyOpenQuickReplays;
    private static KeyMapping keyOpenMorphing;
    private static KeyMapping keyDemorph;
    private static KeyMapping keyTeleport;
    private static KeyMapping keyToggleReplayHud;
    private static KeyMapping keyZoom;

    private static UIDashboard dashboard;
    /* Goes up on every world joined or left, so that what was opened in one is never saved into another */
    private static int worldSession;
    private static boolean inWorld;

    private static CameraController cameraController = new CameraController();
    private static ModelBlockItemRenderer modelBlockItemRenderer = new ModelBlockItemRenderer();
    private static GunItemRenderer gunItemRenderer = new GunItemRenderer();
    private static Films films;
    /** Apart from the films, which are made again in every world; made the first time a menu opens, when the settings are there. */
    private static EntityCaptureMemory entityCaptureMemory;
    private static GunZoom gunZoom;
    private static float originalFramebufferScale;

    public static TextureManager getTextures()
    {
        return textures;
    }

    public static ShadowCasters getShadowCasters()
    {
        return shadowCasters;
    }

    public static GunItemRenderer getGunItemRenderer()
    {
        return gunItemRenderer;
    }

    public static ModelBlockItemRenderer getModelBlockItemRenderer()
    {
        return modelBlockItemRenderer;
    }

    public static SoftTransparency getSoftTransparency()
    {
        return softTransparency;
    }

    public static FluidLiveManager getLiveFluids()
    {
        return liveFluids;
    }

    public static DetachedWindowManager getWindows()
    {
        return windows;
    }

    public static GamepadInput getGamepad()
    {
        return gamepad;
    }

    public static PenInput getPen()
    {
        return pen;
    }

    public static TouchInput getTouch()
    {
        return touch;
    }

    public static GradualFilmConverter getFilmConverter()
    {
        return filmConverter;
    }

    public static FramebufferManager getFramebuffers()
    {
        return framebuffers;
    }

    public static SoundManager getSounds()
    {
        return sounds;
    }

    public static VideoManager getVideos()
    {
        return videos;
    }

    public static BBSFontManager getFonts()
    {
        return fonts;
    }

    public static L10n getL10n()
    {
        return l10n;
    }

    public static ModelManager getModels()
    {
        return models;
    }

    public static FormCategories getFormCategories()
    {
        return formCategories;
    }

    public static ScreenshotRecorder getScreenshotRecorder()
    {
        return screenshotRecorder;
    }

    public static VideoRecorder getVideoRecorder()
    {
        return videoRecorder;
    }

    public static EntitySelectors getSelectors()
    {
        return selectors;
    }

    public static ParticleManager getParticles()
    {
        return particles;
    }

    public static CameraController getCameraController()
    {
        return cameraController;
    }

    public static Films getFilms()
    {
        return films;
    }

    /** What the menus of the capture of entities were left with. */
    public static EntityCaptureMemory getEntityCaptureMemory()
    {
        if (entityCaptureMemory == null)
        {
            entityCaptureMemory = new EntityCaptureMemory();
        }

        return entityCaptureMemory;
    }

    public static GunZoom getGunZoom()
    {
        return gunZoom;
    }

    public static KeyMapping getKeyZoom()
    {
        return keyZoom;
    }

    public static KeyMapping getKeyOpenQuickReplays()
    {
        return keyOpenQuickReplays;
    }

    public static KeyMapping getKeyRecordVideo()
    {
        return keyRecordVideo;
    }

    public static boolean matchesPlaybackControlKey(int key, int scancode)
    {
        for (KeyMapping binding : new KeyMapping[] {keyPlayFilm, keyPauseFilm, keyRecordVideo, keyPlayFilmAndRecord, keyDashboard})
        {
            if (binding != null && binding.matches(new KeyEvent(key, scancode, 0)))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isVideoExportDelayPending()
    {
        return videoExport.isVideoExportDelayPending();
    }

    public static long getVideoExportDelayRemainingMs()
    {
        return videoExport.getVideoExportDelayRemainingMs();
    }

    public static TrackPresentationRegistry getTrackPresentations()
    {
        return trackPresentations;
    }

    /** Returns the dashboard without creating it. Used to avoid creating UI when handling keys (e.g. F6) before user has opened BBS. */
    public static int getWorldSession()
    {
        return worldSession;
    }

    /**
     * Lets go of everything of the world that was left. It is called on the client thread by the disconnect of the game itself:
     * a task queued from the networking event is dropped by that disconnect when the event runs first.
     */
    public static void onWorldLeft()
    {
        if (!inWorld)
        {
            return;
        }

        Minecraft client = Minecraft.getInstance();

        inWorld = false;
        worldSession += 1;
        dashboard = null;
        films = new Films();
        BBSMod.setRegistryManager(null);
        BBSMod.setClientRegistryManager(null);
        PovHandDepth.of(client.gameRenderer).close();
        windows.closeAll();
        TextureTweenManager.get().invalidateAll();
        liveFluids.clear();
        videoExport.onDisconnect(videoRecorder);

        if (videos != null)
        {
            videos.delete();
        }

        if (fonts != null)
        {
            fonts.delete();
        }

        ClientNetwork.resetHandshake();
        films.reset();
        cameraController.reset();
    }

    public static UIDashboard getDashboardIfCreated()
    {
        return dashboard;
    }

    public static UIDashboard getDashboard()
    {
        if (dashboard == null)
        {
            dashboard = new UIDashboard();
        }

        return dashboard;
    }

    public static float getGUIScale()
    {
        Minecraft client = Minecraft.getInstance();

        if (client.gui.screen() instanceof UIScreen)
        {
            return (float) Math.max(UIScreenScale.MIN_SCALE, UIScreenScale.activeScale());
        }

        double scale = UIScreenScale.resolve(BBSSettings.userIntefaceScale.get());

        if (scale <= 0D)
        {
            return (float) Math.max(UIScreenScale.MIN_SCALE, client.getWindow().getGuiScale());
        }

        return (float) scale;
    }

    public static float getOriginalFramebufferScale()
    {
        return Math.max(originalFramebufferScale, 1);
    }

    public static ModelProperties getItemStackProperties(ItemStack stack)
    {
        ModelBlockItemRenderer.Item item = modelBlockItemRenderer.get(stack);

        if (item != null)
        {
            return item.entity.getProperties();
        }

        GunItemRenderer.Item gunItem = gunItemRenderer.get(stack);

        if (gunItem != null)
        {
            return gunItem.properties;
        }

        return null;
    }

    public static void onEndKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo info)
    {
        ClientKeyActions.onEndKey(key, action);
    }

    public static boolean stopPovClipTake(long window, KeyEvent input)
    {
        Minecraft client = Minecraft.getInstance();
        Recorder recorder = films == null ? null : films.getRecorder();

        if (recorder == null || !recorder.isPovClipTake() || window != client.getWindow().handle()
            || !keyRecordReplay.matches(input))
        {
            return false;
        }

        ClientKeyActions.recordReplay();

        return true;
    }

    public static String getLanguageKey()
    {
        return getLanguageKey(BBSSettings.language.get());
    }

    public static String getLanguageKey(String key)
    {
        if (key.isEmpty())
        {
            key = Minecraft.getInstance().options.languageCode;
        }

        return key;
    }

    public static void reloadLanguage(String language)
    {
        l10n.reload(language, BBSMod.getProvider());
        RtlFontManager.invalidate();

        Minecraft mc = Minecraft.getInstance();

        if (mc != null && mc.gui.screen() instanceof UIScreen screen)
        {
            screen.resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        }
        else if (dashboard != null)
        {
            dashboard.resize();
        }
    }

    @Override
    public void onInitializeClient()
    {
        AddonLoader.load(BBSMod.events, "bbs-client-addon", AddonContext.Side.CLIENT);

        AssetProvider provider = BBSMod.getProvider();

        provider.register(new AddonIconSourcePack());

        textures = new TextureManager(provider);
        TextureTweenManager.initialize();
        framebuffers = new FramebufferManager();
        sounds = new SoundManager(provider);
        BBSMod.getLoudness().setWaits(() -> videoRecorder != null && videoRecorder.isRecording());

        /* The game plays a positioned sound with a seed in a client world only for the local player */
        ClientSoundBridge.setPlayer((world, event, category, x, y, z, volume, pitch, seed) ->
            world.playSeededSound(Minecraft.getInstance().player, x, y, z, Holder.direct(event), category, volume, pitch, seed));

        ClientSoundBridge.setFollower((world, event, category, entity, moves, loop, x, y, z, volume, curve, pitch, seed, lifetime, phase, alive) ->
        {
            FollowingSoundInstance instance = new FollowingSoundInstance(event, category, entity, moves, loop, x, y, z, volume, curve, pitch, RandomSource.create(seed), lifetime, phase, alive);

            Minecraft.getInstance().getSoundManager().play(instance);

            return instance;
        });

        videos = new VideoManager();
        fonts = new BBSFontManager();
        l10n = new L10n();
        l10n.register((lang) -> Collections.singletonList(Link.assets("strings/" + lang + ".json")));

        BBSMod.events.post(new RegisterL10nEvent(l10n));

        l10n.reload();

        particles = new ParticleManager(() -> new File(BBSMod.getAssetsFolder(), "particles"));

        BBSMod.events.post(new RegisterModelLoadersEvent());
        BBSMod.events.post(new RegisterFormSectionsEvent());

        models = new ModelManager(provider);
        formCategories = new FormCategories();
        screenshotRecorder = new ScreenshotRecorder(BBSMod.getLocalPath("screenshots"));
        videoRecorder = new VideoRecorder();
        selectors = new EntitySelectors();
        selectors.read();
        films = new Films();

        BBSResources.init();

        URLRepository repository = new URLRepository(BBSMod.getRuntimePath("url_cache"));

        provider.register(new URLSourcePack("http", repository));
        provider.register(new URLSourcePack("https", repository));

        KeybindSettings.registerClasses();
        BBSMod.events.post(new RegisterKeybindsEvent());
        BBSMod.setupConfig(Icons.KEY_CAP, "keybinds", new File(BBSMod.getSettingsFolder(), "keybinds.json"), KeybindSettings::register);
        BBSMod.events.post(new RegisterClientSettingsEvent());

        ClientSettingsBootstrap.setupSettingsAndRegistries(trackPresentations);

        this.registerKeybinds();
        this.registerWorldAndConnectionEvents(provider);
        this.registerTickAndHudEvents();
        this.registerLifecycleEvents(provider);

        BBSRendering.setup();
        softTransparency.getScheduler().register();
        ClientNetwork.setup();

        EntityRendererRegistry.register(BBSMod.ACTOR_ENTITY, ActorEntityRenderer::new);
        EntityRendererRegistry.register(BBSMod.GUN_PROJECTILE_ENTITY, GunProjectileEntityRenderer::new);
        BlockEntityRenderers.register(BBSMod.MODEL_BLOCK_ENTITY, ModelBlockEntityRenderer::new);
        SpecialModelTypesAccessor.bbs$getIdMapper().put(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "gun"), GunItemRenderer.Unbaked.CODEC);
        SpecialModelTypesAccessor.bbs$getIdMapper().put(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "model_block"), ModelBlockItemRenderer.Unbaked.CODEC);

        ClientSettingsBootstrap.ensureDefaultAssetFolders();

        BBSMod.events.post(new RegisterMorphTransportsEvent(ClientMorphApi.getTransports()));
        BBSMod.events.post(new BBSClientReadyEvent());
    }

    private void registerKeybinds()
    {
        keyDashboard = this.createKey("dashboard", InputCodes.KEY_0);
        keyItemEditor = this.createKey("item_editor", InputCodes.KEY_HOME);
        keyPlayFilm = this.createKey("play_film", InputCodes.KEY_RIGHT_CONTROL);
        keyPauseFilm = this.createKey("pause_film", InputCodes.KEY_BACKSLASH);
        keyRecordReplay = this.createKey("record_replay", InputCodes.KEY_RIGHT_ALT);
        keyRecordVideo = this.createKey("record_video", InputCodes.KEY_F4);
        keyPlayFilmAndRecord = this.createKey("play_film_and_record", InputCodes.KEY_F6);
        keyOpenReplays = this.createKey("open_replays", InputCodes.KEY_RIGHT_SHIFT);
        keyOpenQuickReplays = this.createKey("open_quick_replays", InputCodes.KEY_RIGHT_BRACKET);
        keyOpenMorphing = this.createKey("open_morphing", InputCodes.KEY_B);
        keyDemorph = this.createKey("demorph", InputCodes.KEY_PERIOD);
        keyTeleport = this.createKey("teleport", InputCodes.KEY_Y);
        keyToggleReplayHud = this.createKey("toggle_replay_hud", InputCodes.KEY_P);
        keyZoom = this.createKeyMouse("zoom", 2);
    }

    private void registerWorldAndConnectionEvents(AssetProvider provider)
    {
        LevelRenderEvents.AFTER_OPAQUE_TERRAIN.register((context) ->
        {
            if (!BBSRendering.isIrisShadersEnabled())
            {
                BBSRendering.onBeforeEntities();
            }
        });

        /* Fires inside the 26.3 main pass; WorldRendererMixin draws the stage once the pass closes. */
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(SolidFeaturesStage::capture);

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
        {
            /* A proxy can move the player to another world with no disconnect: nothing opened before is of this one */
            worldSession += 1;
            dashboard = null;
            inWorld = true;
            /* The new server may not have BBS: nothing is sent to it until its own handshake arrives */
            ClientNetwork.resetHandshake();
            BBSDynamicLights.clear();

            BBSMod.setRegistryManager(handler.registryAccess());
            BBSMod.setClientRegistryManager(handler.registryAccess());
            ClientSessionApi.notifySessionChanged();
            models.preloadAllAsync();
        });

        ModelBlockPickCallback.EVENT.register((world, pos) -> !ModelBlockPickGuard.isDenied(world, pos));

        SceneRenderBackend.worldChanges(() ->
        {
            liveFluids.clear();
            BBSDynamicLights.clear();
        }, () -> TextureTweenManager.get().invalidateAll());

        URLTextureErrorCallback.EVENT.register((url, error) ->
        {
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            if (menu != null)
            {
                url = url.substring(0, MathUtils.clamp(url.length(), 0, 40));

                if (error == URLError.FFMPEG)
                {
                    menu.context.notifyError(UIKeys.TEXTURE_URL_ERROR_FFMPEG.format(url));
                }
                else if (error == URLError.HTTP_ERROR)
                {
                    menu.context.notifyError(UIKeys.TEXTURE_URL_ERROR_HTTP.format(url));
                }
            }
        });
    }

    private void registerTickAndHudEvents()
    {
        ClientTickEvents.START_CLIENT_TICK.register((client) -> BBSRendering.startTick());

        ClientTickEvents.END_LEVEL_TICK.register((client) ->
        {
            Minecraft mc = Minecraft.getInstance();

            if (!mc.isPaused())
            {
                films.updateEndWorld();
            }

            BBSResources.tick();
        });

        ClientTickEvents.END_CLIENT_TICK.register((client) ->
        {
            Minecraft mc = Minecraft.getInstance();

            windows.tick();
            gamepad.tick();
            liveFluids.tick();
            models.tick();
            BBSMod.getTextStyles().save(false);
            DiscordPresenceManager.INSTANCE.tick();
            McpServerManager.INSTANCE.tick();

            if (BBSMod.getRegistryManager() == null && client.level != null)
            {
                BBSMod.setRegistryManager(client.level.registryAccess());
                BBSMod.setClientRegistryManager(client.level.registryAccess());
            }

            if (mc.gui.screen() instanceof UIScreen screen)
            {
                screen.update();
            }

            cameraController.update();
            films.updateRecordingNotices();
            CapturedEntityHider.update(films);
            CollabPresenceClient.stepCursors();
            CollabPresenceClient.flushPendingCursor();
            CollabCommitClientNetwork.tickCommitColors();

            if (videos != null)
            {
                videos.update();
            }

            if (!mc.isPaused())
            {
                films.update();
                modelBlockItemRenderer.update();
                gunItemRenderer.update();
                textures.update();
            }
            else
            {
                films.updatePausedRecording();
            }

            videoExport.tick(films, videoRecorder);

            while (keyDashboard.consumeClick()) UIScreen.open(getDashboard());
            while (keyItemEditor.consumeClick()) ClientKeyActions.openModelBlockEditor(mc, modelBlockItemRenderer, gunItemRenderer);
            while (keyPlayFilm.consumeClick()) ClientKeyActions.playFilm();
            while (keyPauseFilm.consumeClick()) ClientKeyActions.pauseFilm();
            while (keyRecordReplay.consumeClick()) ClientKeyActions.recordReplay();
            while (keyRecordVideo.consumeClick()) videoExport.keyRecordVideo(mc, films, videoRecorder);
            while (keyPlayFilmAndRecord.consumeClick()) videoExport.keyPlayFilmAndRecord(films, videoRecorder);
            while (keyOpenReplays.consumeClick()) ClientKeyActions.openReplays();
            while (keyOpenQuickReplays.consumeClick())
            {
                if (!UIQuickReplayOverlayPanel.isOpened())
                {
                    ClientKeyActions.openQuickReplays();
                }
            }
            while (keyOpenMorphing.consumeClick())
            {
                UIDashboard d = getDashboard();

                UIScreen.open(d);
                d.setPanel(d.getPanel(UIMorphingPanel.class));
            }
            while (keyDemorph.consumeClick()) ClientNetwork.sendPlayerForm(null);
            while (keyTeleport.consumeClick()) ClientKeyActions.teleport();
            while (keyToggleReplayHud.consumeClick()) BBSSettings.replayHud.set(!BBSSettings.replayHud.get());

            if (mc.player != null)
            {
                boolean zoom = keyZoom.isDown();
                ItemStack stack = mc.player.getMainHandItem();

                if (gunZoom == null && zoom && stack.getItem() == BBSMod.GUN_ITEM)
                {
                    GunProperties properties = GunProperties.get(stack);

                    ClientNetwork.sendZoom(true);
                    gunZoom = new GunZoom(properties.fovTarget, properties.fovInterp, properties.fovDuration);
                }
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "hud"), (drawContext, tickDelta) ->
        {
            BBSRendering.renderHud(drawContext, tickDelta.getGameTimeDeltaPartialTick(false));

            if (gunZoom != null)
            {
                gunZoom.update(keyZoom.isDown(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

                if (gunZoom.canBeRemoved())
                {
                    ClientNetwork.sendZoom(false);
                    gunZoom = null;
                }
            }
        });
    }

    private void registerLifecycleEvents(AssetProvider provider)
    {
        ClientLifecycleEvents.CLIENT_STOPPING.register((e) ->
        {
            DiscordPresenceManager.INSTANCE.shutdown();
            McpServerManager.INSTANCE.shutdown();
            windows.closeAll();
            BBSMod.getTextStyles().save(true);
            TextureTweenManager.get().invalidateAll();
            liveFluids.clear();
            BBSDynamicLights.clear();
            SettingsThread.flush();

            if (videoRecorder != null)
            {
                videoRecorder.close();
            }

            BBSMod.events.post(new AddonShutdownEvent());
            BBSResources.stopWatchdog();
            BBSRendering.deleteEffects();

            if (videos != null)
            {
                videos.delete();
            }

            if (fonts != null)
            {
                fonts.delete();
            }
        });

        ClientLifecycleEvents.CLIENT_STARTED.register((e) ->
        {
            BBSRendering.setupFramebuffer();
            provider.register(new MinecraftSourcePack());

            Window window = Minecraft.getInstance().getWindow();

            originalFramebufferScale = window.getWidth() / window.getScreenWidth();

            models.preloadAllAsync();
            DiscordPresenceManager.INSTANCE.init();
            DiscordPresenceManager.INSTANCE.onClientStarted();
            McpServerManager.INSTANCE.init();
        });
    }

    private KeyMapping createKey(String id, int key)
    {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key." + BBSMod.MOD_ID + "." + id,
            InputConstants.Type.KEYBOARD,
            SdlInput.toScancode(key),
            BBS_KEY_CATEGORY
        ));
    }

    private KeyMapping createKeyMouse(String id, int button)
    {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key." + BBSMod.MOD_ID + "." + id,
            InputConstants.Type.MOUSE,
            SdlInput.toSdlButton(button),
            BBS_KEY_CATEGORY
        ));
    }
}
