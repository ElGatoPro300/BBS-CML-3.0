import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.pov.PovCameraRig;
import mchorse.bbs_mod.film.pov.PovCameraShake;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.pov.PovHeadCamera;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.model.ArmBoneVisibilityScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.PovBossBarAccessor;
import mchorse.bbs_mod.mixin.client.iris.IrisRenderingPipelineAccessor;
import mchorse.bbs_mod.utils.WorldExportWindowSession;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ClientBossBar;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.toast.AdvancementToast;
import net.minecraft.client.toast.RecipeToast;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.mixin.GameRendererAccessor;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;

import org.lwjgl.opengl.GL11;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A temporary world and source film; the test leaves existing films and worlds untouched. */
public final class PovWorldClientCheck implements BBSAddonMod
{
    private final PovWorldClientCheckCollab collab = new PovWorldClientCheckCollab();
    private boolean started;
    private boolean stopped;
    private int ticks;
    private int renderedFrames;
    private int previousFrame = -1;
    private String previousPack;
    private boolean previousShaders;
    private boolean previousPause;
    private boolean previousHud;
    private Film film;
    private PovCameraClientClip clip;
    private ItemStack liveMain;
    private ItemStack liveOff;
    private Arm liveArm;
    private Replay source;
    private BaseType recordedMain;
    private BaseType recordedOff;
    private boolean exportViewport;
    private final PovWorldClientCheckMenus menus = new PovWorldClientCheckMenus();
    private final PovWorldClientCheckGui guis = new PovWorldClientCheckGui();
    private final PovWorldClientCheckEffects screenEffects = new PovWorldClientCheckEffects();
    private final PovWorldClientCheckParticles particles = new PovWorldClientCheckParticles();
    private final PovWorldClientCheckBonusViews bonusViews = new PovWorldClientCheckBonusViews();
    private final WorldExportWindowSession exportWindow = new WorldExportWindowSession();
    private final PovWorldClientCheckVideo encodedVideo = new PovWorldClientCheckVideo();
    private final PovWorldClientCheckCameraParts cameraParts = new PovWorldClientCheckCameraParts();
    private final PovWorldClientCheckPausedRecording pausedRecording = new PovWorldClientCheckPausedRecording();
    private final PovWorldClientCheckEditorExport editorExport = new PovWorldClientCheckEditorExport();
    private final PovWorldClientCheckInput input = new PovWorldClientCheckInput();
    private final PovWorldClientCheckPointer pointer = new PovWorldClientCheckPointer();
    private final PovWorldClientCheckToasts toasts = new PovWorldClientCheckToasts();
    private final PovWorldClientCheckChat chat = new PovWorldClientCheckChat();
    private final PovWorldClientCheckHandPaint handPaint = new PovWorldClientCheckHandPaint();
    private final PovWorldClientCheckMasterImpact masterImpact = new PovWorldClientCheckMasterImpact();
    private final PovWorldClientCheckDepth depth = new PovWorldClientCheckDepth();
    private final PovWorldClientCheckDepthOcclusion depthOcclusion = new PovWorldClientCheckDepthOcclusion();

    @FunctionalInterface
    public interface Capture
    {
        void save(String name) throws Exception;
    }

    public static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private void finish(boolean passed, Throwable error)
    {
        if (error != null)
        {
            System.err.println("FAIL: native POV world check");
            error.printStackTrace();
        }

        MinecraftClient client = MinecraftClient.getInstance();
        this.encodedVideo.restore();
        this.cameraParts.restore();
        this.depthOcclusion.restore();
        try
        {
            this.editorExport.restore();
            this.pausedRecording.restore();
        }
        catch (Exception failure)
        {
            passed = false;
            failure.printStackTrace();
        }
        if (this.exportViewport)
        {
            BBSRendering.setCustomSize(false);
            this.exportViewport = false;
        }
        this.exportWindow.restore();
        if (this.film != null)
        {
            Films.stopFilm(this.film.getId());
        }
        client.options.pauseOnLostFocus = this.previousPause;
        client.options.hudHidden = this.previousHud;
        Iris.getIrisConfig().setShaderPackName(this.previousPack);
        Iris.getIrisConfig().setShadersEnabled(this.previousShaders);
        this.stopped = true;

        try
        {
            Files.writeString(Path.of(System.getenv("BBS_POV_CHECK_RESULT")), passed ? "PASS" : "FAIL");
        }
        catch (Exception failure)
        {
            throw new IllegalStateException(failure);
        }

        client.scheduleStop();
    }

    private void capture(String name) throws Exception
    {
        Path folder = Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent();
        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            image.writeTo(folder.resolve(name + ".png"));
        }
    }

    private void prepare(MinecraftClient client) throws Exception
    {
        this.film = new Film();
        this.film.setId("pov-world-fixture");
        BBSModClient.getModels().getModel("emoticons/steve");
        Replay source = this.film.replays.addReplay();
        this.source = source;
        ModelForm form = new ModelForm();
        form.model.set("player/steve");
        source.form.set(form);
        source.pov.enabled.set(true);
        source.keyframes.x.insert(0F, client.player.getX());
        source.keyframes.y.insert(0F, client.player.getY());
        source.keyframes.z.insert(0F, client.player.getZ());
        source.keyframes.yaw.insert(0F, 0D);
        source.keyframes.headYaw.insert(0F, 0D);
        source.keyframes.pitch.insert(0F, 0D);
        PovCapture take = new PovCapture(source);
        this.captureOverlays(client, take);
        take.merge(source);
        for (Clip visual : source.pov.actions.get())
        {
            visual.duration.set(1000);
        }
        this.menus.prepare(client, source);
        this.guis.prepare(source);
        this.screenEffects.prepare(source);
        this.particles.prepare(source);
        this.pointer.prepare(source);
        source.pov.hand.worldInteraction.insert(0F, true);
        source.pov.hand.replayInteraction.insert(0F, true);
        source.pov.hand.activeHand.removeAll();
        source.pov.hand.activeItem.removeAll();
        source.pov.hand.useTime.removeAll();
        source.pov.hand.leftMainArm.removeAll();
        source.pov.hand.activeHand.insert(0F, 2);
        source.pov.hand.activeItem.insert(0F, HotbarClientItems.encode(new ItemStack(Items.SHIELD)));
        source.pov.hand.useTime.insert(0F, 10);
        source.pov.hand.leftMainArm.insert(0F, true);

        this.clip = new PovCameraClientClip();
        this.clip.hardcoreLook.set(true);
        this.clip.selector.set(0);
        this.clip.duration.set(1000);
        this.film.camera.addClip(this.clip);

        this.liveMain = new ItemStack(Items.DIAMOND_SWORD);
        this.liveOff = ItemStack.EMPTY;
        client.player.setStackInHand(Hand.MAIN_HAND, this.liveMain);
        client.player.setStackInHand(Hand.OFF_HAND, this.liveOff);
        this.liveArm = client.player.getMainArm();
        this.depthOcclusion.prepare(this.film);
        Films.playFilm(this.film, true);
        this.depthOcclusion.hideOccluder();
    }

    private TutorialToast prepareNotifications(MinecraftClient client)
    {
        client.getToastManager().clear();
        client.getToastManager().add(SystemToast.create(client, SystemToast.Type.PERIODIC_NOTIFICATION,
            Text.literal("POV system fixture"), Text.translatable("recipe.toast.description").formatted(Formatting.RED)));
        TutorialToast tutorial = new TutorialToast(TutorialToast.Type.MOUSE,
            Text.literal("POV tutorial fixture"), Text.literal("Saved tutorial content"), true);
        client.getToastManager().add(tutorial);
        client.getToastManager().add(new AdvancementToast(Advancement.Builder.create()
            .display(new ItemStack(Items.EMERALD), Text.literal("POV advancement fixture"), Text.empty(), null,
                AdvancementFrame.CHALLENGE, true, true, false)
            .build(Identifier.of("bbs", "pov_fixture"))));
        client.getToastManager().add(new RecipeToast(new RecipeEntry<>(Identifier.of("bbs", "pov_fixture"),
            new ShapelessRecipe("", CraftingRecipeCategory.MISC, new ItemStack(Items.DIAMOND),
                DefaultedList.copyOf(Ingredient.EMPTY, Ingredient.ofItems(Items.OAK_LOG))))));
        return tutorial;
    }

    private void captureOverlays(MinecraftClient client, PovCapture take)
    {
        UUID id = UUID.randomUUID();
        Map<UUID, ClientBossBar> bars = ((PovBossBarAccessor) client.inGameHud.getBossBarHud()).bbs$getPovBossBars();
        client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 600, 1, false, false, true));
        bars.put(id, new ClientBossBar(id, Text.literal("POV fixture"), 0.75F,
            BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10, false, false, false));
        Screen screen = client.currentScreen;
        client.inGameHud.getChatHud().addMessage(Text.literal("POV chat fixture").formatted(Formatting.AQUA));
        client.setScreen(new ChatScreen("/say visual-only fixture"));
        TutorialToast tutorial = this.prepareNotifications(client);
        try
        {
            take.capture(0);
            tutorial.setProgress(0.75F);
            take.capture(20);
            require(take.data.overlays.effects.getList().size() == 1 && take.data.overlays.bosses.getList().size() == 1,
                "Live overlay capture did not record native effects and boss bars");
            PovChatClip chat = take.data.actions.getClips(PovChatClip.class).getFirst();
            require(chat.focused.interpolate(0F, false)
                && chat.input.interpolate(0F, "").startsWith("/say") && !chat.history.interpolate(0F).lines().isEmpty(),
                "Chat capture must preserve rich history and focused input without executing it");
            List<PovToastClip> notifications = take.data.actions.getClips(PovToastClip.class);
            require(notifications.size() == 4 && notifications.stream().map(clip -> clip.type.get()).distinct().count() == 4,
                "Notification capture must preserve four distinct vanilla families without duplicate events");
            require(notifications.stream().noneMatch(clip -> clip.layer.get().equals(chat.layer.get())),
                "Simultaneous chat and notification clips must remain independently selectable on the native timeline");
            require(notifications.stream().anyMatch(clip -> clip.type.get().equals("tutorial") && clip.progress.interpolate(20F, 0F) == 0.75F)
                && notifications.stream().anyMatch(clip -> clip.type.get().equals("system") && clip.heading.interpolate(0F).plain().equals("POV system fixture"))
                && notifications.stream().anyMatch(clip -> clip.type.get().equals("recipe") && HotbarClientItems.decode(clip.item.interpolate(0F, "")).isOf(Items.DIAMOND)),
                "Saved notification content, tutorial progress or registry-aware recipe item was replaced by a preset");
            require(notifications.stream().filter(clip -> clip.type.get().equals("system"))
                .allMatch(clip -> clip.message.interpolate(0F).rich().contains("red")
                    && clip.message.interpolate(0F).rich().contains("recipe.toast.description")),
                "Native system notification capture discarded text style or its original logical translation component");
            System.out.println("PASS: actual advancement, recipe, tutorial and system notification capture");
        }
        finally
        {
            client.getToastManager().clear();
            client.player.removeStatusEffect(StatusEffects.SPEED);
            bars.remove(id);
            client.setScreen(screen);
        }
    }

    private void captureExport(String name) throws Exception
    {
        if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)
        {
            int depth = ((IrisRenderingPipelineAccessor) pipeline).bbs$renderTargets().getDepthTexture();
            require(depth == BBSRendering.getFramebuffer().getDepthAttachment(),
                "Iris retained another framebuffer's depth texture during export");
        }
        Texture texture = BBSRendering.getTexture();
        require(texture.width == 1280 && texture.height == 720, "POV export viewport did not render at the requested size");
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        try (NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            image.mirrorVertically();
            int edge = image.getColor(texture.width - 1, 0);
            boolean covered = false;
            for (int y = 8; y < texture.height; y += 8)
            {
                covered |= image.getColor(texture.width - 1, y) != edge;
            }
            require(covered, "The export scene did not cover its right edge");
            image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve(name + ".png"));
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }

        System.out.println("CAPTURED: 1280x720 export surface diagnostic " + name);
    }

    private void exportSteps() throws Exception
    {
        if (this.ticks == 200)
        {
            this.exportViewport = true;
            this.exportWindow.begin(1280, 720);
            if (this.encodedVideo.enabled())
            {
                this.encodedVideo.start();
            }
            else
            {
                BBSRendering.setCustomSize(true, 1280, 720);
            }
        }
        if (this.ticks == 210)
        {
            this.captureExport("export-1280x720");
            this.clip.hands.set(false);
            this.clip.hud.set(false);
            this.clip.crosshair.set(false);
        }
        if (this.ticks == 215)
        {
            if (!this.encodedVideo.enabled())
            {
                this.captureExport("export-scene-only");
            }
            this.encodedVideo.stop();
            this.clip.hands.set(true);
            this.clip.hud.set(true);
            this.clip.crosshair.set(true);
            BBSRendering.setCustomSize(false);
            this.exportViewport = false;
            this.exportWindow.restore();
        }
    }

    private void verifyFrame(MinecraftClient client)
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        require(frame != null && frame.clip() == this.clip, "Playback did not resolve the native POV source");
        require(client.currentScreen == null, "Visual playback must never install or interact with a real menu");
        require(client.player.getMainHandStack() == this.liveMain, "Drawing POV leaked the main-hand stack");
        require(client.player.getOffHandStack() == this.liveOff, "Drawing POV leaked the offhand stack");
        require(client.player.getMainArm() == this.liveArm, "Drawing POV leaked handedness");
        require(!client.player.isUsingItem(), "Drawing POV leaked item-use flags");
        require(client.player.getActiveItem().isEmpty(), "Drawing POV leaked the active item");
        require(!client.player.hasStatusEffect(StatusEffects.SPEED)
            && ((PovBossBarAccessor) client.inGameHud.getBossBarHud()).bbs$getPovBossBars().isEmpty(),
            "Rendering recorded overlays changed real status effects or boss bars");
        ModelForm form = (ModelForm) this.source.form.get();
        require(form.color.getRuntimeValue() == null && form.pose.getRuntimeValue() == null,
            "POV arm drawing leaked runtime values into the source form");
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "POV rendering left an OpenGL error");
    }

    private MatrixStack hurtMatrix(MinecraftClient client, float delta)
    {
        MatrixStack actual = new MatrixStack();
        ((GameRendererAccessor) client.gameRenderer).invokeBobHurt(actual, delta);
        return actual;
    }

    private void cameraSteps() throws Exception
    {
        if (this.ticks == 96 || this.ticks == 166)
        {
            float tick = PovPlaybackFrame.current(0F).tick();
            this.source.pov.camera.hurtTime.insert(tick, 10);
            this.source.pov.camera.maxHurtTime.insert(tick, 10);
            this.source.pov.camera.damageYaw.insert(tick, 0F);
        }
        if (this.ticks == 100 || this.ticks == 170)
        {
            this.capture(this.ticks == 100 ? "hurt-vanilla" : "hurt-iris");
        }
        if (this.ticks == 101 || this.ticks == 171)
        {
            this.source.pov.camera.hurtTime.insert(PovPlaybackFrame.current(0F).tick(), 0);
        }
    }

    private void verifyHeadCamera()
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        ModelForm form = (ModelForm) frame.entity().getForm();
        Pose previous = form.pose.getRuntimeValue();
        Position eye = new Position();
        PovCameraRig.apply(eye, frame.entity(), 0F, 0, 0D, 0D, 0D, 70F);
        Pose pose = new Pose();
        PoseTransform head = new PoseTransform();
        head.rotate.z = (float) Math.toRadians(20D);
        pose.transforms.put("head", head);
        form.pose.setRuntimeValue(pose);
        try
        {
            CameraWorkCameraController camera = (CameraWorkCameraController) BBSModClient.getCameraController().getCurrent();
            require(PovHeadCamera.apply(eye, frame.entity(), camera.getContext().entities, 0F),
                "The configured player model did not expose its head bone");
            require(Float.isFinite(eye.angle.roll) && Math.abs(eye.angle.roll) > 10F,
                "The camera did not follow authored head rotation");
            require(Double.isFinite(eye.point.x) && Double.isFinite(eye.point.y) && Double.isFinite(eye.point.z),
                "Head tracking produced invalid coordinates");
            System.out.println("PASS: posed native head-bone camera; roll=" + eye.angle.roll);
        }
        finally
        {
            form.pose.setRuntimeValue(previous);
        }
    }

    private void hudSteps() throws Exception
    {
        if (this.ticks == 72 || this.ticks == 152)
        {
            this.verifyHeadCamera();
            float tick = PovPlaybackFrame.current(0F).tick();
            this.source.pov.hud.inventoryVisible.insert(tick, true);
            this.source.pov.hud.cursorVisible.insert(tick, true);
            this.source.pov.hud.cursorX.insert(tick, 0.7D);
            this.source.pov.hud.cursorY.insert(tick, 0.4D);
            this.source.pov.hud.cursorItem.insert(tick, HotbarClientItems.encode(new ItemStack(Items.DIAMOND)));
            this.source.pov.hud.inventory.get(0).insert(tick, HotbarClientItems.encode(new ItemStack(Items.APPLE, 12)));
            this.source.pov.hud.inventory.get(26).insert(tick, HotbarClientItems.encode(new ItemStack(Items.GLASS, 32)));
            Transform hearts = new Transform();
            hearts.translate.x = -15F;
            hearts.translate.y = -12F;
            this.source.pov.hud.heartsLayout.insert(tick, hearts);
            this.clip.hardcoreLook.set(true);
        }
        if (this.ticks == 78 || this.ticks == 158)
        {
            this.capture(this.ticks == 78 ? "inventory-head-vanilla" : "inventory-head-iris");
            System.out.println("PASS: recorded inventory, carried item, cursor and component HUD transforms");
        }
        if (this.ticks == 79 || this.ticks == 159)
        {
            float tick = PovPlaybackFrame.current(0F).tick();
            this.source.pov.hud.inventoryVisible.insert(tick, false);
            this.source.pov.hud.cursorVisible.insert(tick, false);
            this.source.pov.hud.heartsLayout.insert(tick, new Transform());
            this.clip.hardcoreLook.set(false);
        }
    }

    private void armSteps() throws Exception
    {
        if (this.ticks == 82)
        {
            BodyPart part = new BodyPart("0");
            BlockForm block = new BlockForm();
            block.blockState.set(Blocks.DIAMOND_BLOCK.getDefaultState());
            part.setForm(block);
            part.bone.set("left_arm_item");
            part.transform.get().scale.set(0.4F);
            ((ModelForm) this.source.form.get()).parts.add(part);
        }
        if (this.ticks == 91 || this.ticks == 225)
        {
            if (this.ticks == 225)
            {
                this.capture("cubic-arm-iris");
            }
            ModelForm bobj = new ModelForm();
            bobj.model.set("emoticons/steve");
            this.source.pov.hand.baseForm.set(bobj);
            this.source.pov.hand.mainItem.removeAll();
            this.source.pov.hand.offItem.removeAll();
            this.source.pov.hand.mainItem.insert(0F, "");
            this.source.pov.hand.offItem.insert(0F, "");
        }
        if (this.ticks == 94 || this.ticks == 228)
        {
            ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(this.source.pov.hand.baseForm.get());
            ModelInstance model = renderer.getModel();
            require(model != null && model.fpMain != null, "The native BOBJ first-person slot did not load");
            Map<BOBJBone, Float> alpha = new IdentityHashMap<>();
            for (BOBJBone bone : model.getModel().getAllBOBJBones())
            {
                alpha.put(bone, bone.alpha);
            }
            try (ArmBoneVisibilityScope visibility = new ArmBoneVisibilityScope(model.getModel(), model.fpMain.group))
            {
                visibility.mask();
                require(alpha.keySet().stream().anyMatch(bone -> bone.alpha == 0F), "The BOBJ arm mask did not hide body bones");
            }
            require(alpha.entrySet().stream().allMatch(entry -> entry.getKey().alpha == entry.getValue()),
                "The BOBJ arm mask leaked alpha into shared model bones");
            this.capture(this.ticks == 94 ? "bobj-arm-vanilla" : "bobj-arm-iris");
            this.source.pov.hand.baseForm.set(null);
            this.source.pov.hand.mainItem.fromData(this.recordedMain);
            this.source.pov.hand.offItem.fromData(this.recordedOff);
            System.out.println("PASS: native BOBJ first-person slots and scoped bone alpha");
        }
    }

    private void verifyHurtCamera(MinecraftClient client)
    {
        BaseType saved = this.source.pov.camera.toData();
        int hurt = client.player.hurtTime;
        int maximum = client.player.maxHurtTime;
        float start = PovPlaybackFrame.current(0F).tick() - 0.5F;
        float strength = client.options.getDamageTiltStrength().getValue().floatValue();

        try
        {
            client.player.hurtTime = 8;
            client.player.maxHurtTime = 10;
            this.source.pov.camera.hurtTime.removeAll();
            this.source.pov.camera.maxHurtTime.removeAll();
            this.source.pov.camera.damageYaw.removeAll();
            this.source.pov.camera.deathTime.removeAll();
            this.source.pov.camera.hurtTime.insert(start, 5);
            this.source.pov.camera.maxHurtTime.insert(start, 10);
            this.source.pov.camera.damageYaw.insert(start, 90F);
            this.source.pov.camera.deathTime.insert(start, 1);
            MatrixStack expected = new MatrixStack();
            expected.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(BBSModClient.getCameraController().getRoll()));
            PovCameraShake.apply(expected, new PovHurtSample(4.5F, 10, 90F, 1.5F), strength);
            require(this.hurtMatrix(client, 0F).peek().getPositionMatrix().equals(expected.peek().getPositionMatrix(), 0.00001F),
                "The real GameRenderer hook did not use recorded hurt/death inputs");
            require(this.hurtMatrix(client, 0.9F).peek().getPositionMatrix().equals(expected.peek().getPositionMatrix(), 0.00001F),
                "Render delta must not advance a camera sample independently of its film cursor");
            MatrixStack neutral = new MatrixStack();
            neutral.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(BBSModClient.getCameraController().getRoll()));
            this.clip.cameraShake.set(false);
            require(this.hurtMatrix(client, 0F).peek().getPositionMatrix().equals(neutral.peek().getPositionMatrix(), 0.00001F),
                "Disabling clip shake must suppress recorded and real-player tilt");
            this.clip.cameraShake.set(true);
            this.source.pov.cameraShake.set(false);
            require(this.hurtMatrix(client, 0F).peek().getPositionMatrix().equals(neutral.peek().getPositionMatrix(), 0.00001F),
                "Disabling replay shake must suppress recorded and real-player tilt");
            this.source.pov.cameraShake.set(true);

            Replay captureTarget = new Replay("hurt-capture");
            captureTarget.pov.enabled.set(true);
            captureTarget.pov.camera.disabledTracks.get().add("death_time");
            PovCapture take = new PovCapture(captureTarget);
            take.capture(42);
            take.merge(captureTarget);
            require(captureTarget.pov.camera.hurtTime.interpolate(42F, 0) == 8
                && captureTarget.pov.camera.maxHurtTime.interpolate(42F, 0) == 10
                && captureTarget.pov.camera.deathTime.isEmpty(), "Live camera capture ignored its inputs or selective recording");
            PovWorldClientCheckCapture.verify();
            System.out.println("PASS: recorded hurt/death hook, frozen sampling, clip/replay toggles and selective capture; shaders="
                + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            this.source.pov.camera.fromData(saved);
            this.source.pov.cameraShake.set(true);
            this.clip.cameraShake.set(true);
            client.player.hurtTime = hurt;
            client.player.maxHurtTime = maximum;
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        WorldRenderEvents.END.register(context -> this.renderedFrames++);
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (this.stopped)
            {
                return;
            }
            try
            {
                if (!this.started && client.getOverlay() == null)
                {
                    this.started = true;
                    this.previousPause = client.options.pauseOnLostFocus;
                    this.previousHud = client.options.hudHidden;
                    this.previousPack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    this.previousShaders = Iris.getIrisConfig().areShadersEnabled();
                    client.options.pauseOnLostFocus = false;
                    Iris.getIrisConfig().setShadersEnabled(false);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    client.createIntegratedServerLoader().createAndStart("pov-native-fixture-" + System.currentTimeMillis(),
                        new LevelInfo("pov-native-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                            true, new GameRules(), DataConfiguration.SAFE_MODE),
                        new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
                }
                if (client.world == null || client.player == null)
                {
                    return;
                }
                if (this.ticks < 240 && this.previousFrame == this.renderedFrames) return;
                this.previousFrame = this.renderedFrames;
                this.ticks++;
                if (this.ticks == 215 && !this.encodedVideo.ready(this::captureExport))
                {
                    /* Wait for rendered frames instead of mistaking catch-up ticks for encoder output. */
                    this.ticks--;
                    return;
                }
                this.exportSteps();
                this.cameraSteps();
                this.hudSteps();
                this.armSteps();
                this.handPaint.steps(this.ticks, this.source);
                this.masterImpact.steps(this.ticks, this.film, this::capture);
                this.cameraParts.steps(this.ticks, this.source, this::capture);
                this.guis.steps(this.ticks, this::capture);
                this.screenEffects.steps(this.ticks, this::capture);
                this.particles.steps(this.ticks, this::capture);
                this.bonusViews.steps(this.ticks);
                this.collab.steps(this.ticks);
                this.menus.steps(this.ticks, this.source, this::capture);
                this.pointer.steps(this.ticks);
                this.toasts.steps(this.ticks);
                this.chat.steps(this.ticks);
                this.depth.steps(this.ticks);
                PovWorldClientCheckHandEditor.steps(this.ticks);
                this.depthOcclusion.steps(this.ticks, this.source, this::capture);
                if (this.depthOcclusion.isPending())
                {
                    this.ticks--;
                    return;
                }
                if (this.ticks == 30)
                {
                    client.setScreen(null);
                    client.player.getAbilities().flying = true;
                    client.player.setPosition(client.player.getX(), 180D, client.player.getZ());
                    ItemStack recorded = new ItemStack(Items.COBBLESTONE);
                    recorded.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
                    client.player.setStackInHand(Hand.MAIN_HAND, recorded);
                    client.player.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.SHIELD));
                }
                if (this.ticks == 60)
                {
                    this.prepare(client);
                }
                if (this.ticks > 65 && this.ticks < 230)
                {
                    this.verifyFrame(client);
                }
                this.input.steps(this.ticks);
                if (this.ticks == 80)
                {
                    this.recordedMain = this.source.pov.hand.mainItem.toData();
                    this.recordedOff = this.source.pov.hand.offItem.toData();
                    this.source.pov.hand.mainItem.removeAll();
                    this.source.pov.hand.offItem.removeAll();
                    this.source.pov.hand.mainItem.insert(0F, "");
                    this.source.pov.hand.offItem.insert(0F, "");
                    this.source.pov.hand.color.insert(0F, new Color(1F, 0.2F, 0.2F, 1F));
                }
                if (this.ticks == 90)
                {
                    ModelFormRenderer arms =
                        (ModelFormRenderer) FormUtilsClient.getRenderer(this.source.form.get());
                    require(arms.getAnimator() != null, "The POV arm form did not initialize its animator");
                    require(arms.getModel().fpMain != null && arms.getModel().fpOffhand != null, "The fixture model has no first-person arm slots");
                    this.capture("custom-arm");
                    this.source.pov.hand.mainItem.fromData(this.recordedMain);
                    this.source.pov.hand.offItem.fromData(this.recordedOff);
                }
                if (this.ticks == 100)
                {
                    this.capture("vanilla");
                    System.out.println("PASS: native POV camera, HUD, glint block and scoped item-use state without shaders");
                    this.clip.hands.set(false);
                }
                if (this.ticks == 110)
                {
                    this.verifyHurtCamera(client);
                    this.capture("hands-disabled");
                    this.clip.hands.set(true);
                    this.clip.perspective.set(1);
                }
                if (this.ticks == 120)
                {
                    this.capture("third-person");
                    this.clip.perspective.set(0);
                    Iris.getIrisConfig().setShaderPackName(System.getenv("BBS_POV_SHADER_PACK"));
                    Iris.getIrisConfig().setShadersEnabled(true);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                }
                if (this.ticks == 220)
                {
                    this.verifyHurtCamera(client);
                    require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Iris shader pack did not activate");
                    this.capture("iris");
                    System.out.println("PASS: native POV rendering with Iris and " + System.getenv("BBS_POV_SHADER_PACK"));
                }
                if (this.ticks == 222)
                {
                    this.source.pov.hand.mainItem.removeAll();
                    this.source.pov.hand.offItem.removeAll();
                    this.source.pov.hand.mainItem.insert(0F, "");
                    this.source.pov.hand.offItem.insert(0F, "");
                }
                if (this.ticks == 228)
                {
                    this.capture("iris-custom-arm");
                }
                if (this.ticks == 170)
                {
                    this.capture("iris-opaque");
                    ItemStack glass = new ItemStack(Items.GLASS);
                    glass.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
                    this.source.pov.hand.mainItem.removeAll();
                    this.source.pov.hand.mainItem.insert(0F, HotbarClientItems.encode(glass));
                }
                if (this.ticks == 230)
                {
                    Films.stopFilm(this.film.getId());
                    require(PovPlaybackFrame.current(0F) == null, "Stopping a film leaked its POV source");
                }
                if (this.ticks == 240)
                {
                    if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)
                    {
                        require(((IrisRenderingPipelineAccessor) pipeline).bbs$renderTargets().getDepthTexture() == client.getFramebuffer().getDepthAttachment(),
                            "Iris did not restore the normal framebuffer depth after normal world rendering resumed");
                    }
                    this.capture("stopped");
                    this.pausedRecording.start();
                }
                if (this.ticks > 240 && this.editorExport.step(this.pausedRecording, this.source))
                {
                    this.finish(true, null);
                }
            }
            catch (Throwable error)
            {
                this.finish(false, error);
            }
        });
    }
}
