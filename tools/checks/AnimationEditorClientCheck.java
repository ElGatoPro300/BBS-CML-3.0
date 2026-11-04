import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerScript;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerControllerQueries;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;
import mchorse.bbs_mod.utils.PreviewTickClock;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import net.irisshaders.iris.Iris;

import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Run with tools/check_java_fixture.py AnimationEditorClientCheck --client. */
public class AnimationEditorClientCheck implements BBSAddonMod
{
    private int ticks;
    private boolean started;
    private boolean checked;
    private boolean originalShaders;
    private int studioTicks;
    private float studioMinimum = Float.POSITIVE_INFINITY;
    private float studioMaximum = Float.NEGATIVE_INFINITY;

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (client.getOverlay() != null) return;
            if (!this.started)
            {
                this.started = true;
                this.originalShaders = Iris.getIrisConfig().areShadersEnabled();
                boolean shaders = Boolean.getBoolean("bbs.fixture.shaders");
                if (Iris.getIrisConfig().areShadersEnabled() != shaders) IrisUtils.toggleShaders();
                System.out.println("CHECK: fixture shaders enabled=" + Iris.getIrisConfig().areShadersEnabled());
                client.createIntegratedServerLoader().createAndStart("animation-controller-fixture-" + System.currentTimeMillis(),
                    new LevelInfo("animation-controller-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null) return;
            if (this.checked)
            {
                if (this.studioTicks < 60)
                {
                    try
                    {
                        this.checkStudioIdle();
                    }
                    catch (Throwable error)
                    {
                        this.studioTicks = 60;
                        System.err.println("FAIL: studio idle playback");
                        error.printStackTrace();
                        this.stopFixture();
                    }
                }
                Path toggle = client.runDirectory.toPath().resolve("toggle-shaders");
                if (Files.exists(toggle))
                {
                    try
                    {
                        Files.delete(toggle);
                        IrisUtils.toggleShaders();
                        System.out.println("CHECK: shaders enabled=" + Iris.getIrisConfig().areShadersEnabled());
                    }
                    catch (Exception error)
                    {
                        error.printStackTrace();
                    }
                }
                return;
            }
            if (++this.ticks < 100) return;
            this.checked = true;
            try
            {
                this.check();
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: animation editor client check");
                error.printStackTrace();
            }
        });
    }

    private void check() throws Exception
    {
        String id = "player/steve_as112_experimental";
        ModelInstance model = BBSModClient.getModels().loadModel(id);
        require(model != null && model.animations.animations.size() == 629, "Imported Steve animations did not load");
        require(!model.procedural, "Imported Steve selected the procedural animator");
        ActionsConfig overrides = new ActionsConfig();
        UIActionsConfigEditor editor = new UIActionsConfigEditor(() -> {}, () -> {});
        editor.setConfigs(overrides, model.animations.animations.keySet(), List.of("idle"));
        require(overrides.actions.isEmpty(), "Selecting an action silently created an override");
        editor.fadeOut.callback.accept(2.5D);
        require(overrides.getConfig("idle").fadeOut == 2.5F, "Editor did not persist the fractional exit duration");
        editor.resetAction();
        require(overrides.actions.isEmpty(), "Reset did not restore inheritance");
        ModelForm form = new ModelForm();
        ModelFormRenderer renderer = new ModelFormRenderer(form)
        {
            @Override
            public ModelInstance getModel()
            {
                return model;
            }
        };
        renderer.ensureAnimator(0F);
        Animator animator = (Animator) renderer.getAnimator();
        require(animator.idle.action.id.equals(model.animations.get("as112/bob").id), "Model defaults were ignored");
        form.actions.get().actions.put("idle", new ActionConfig("as112/walk"));
        renderer.ensureAnimator(0F);
        require(animator.idle.action.id.equals(model.animations.get("as112/walk").id), "Form did not override its model defaults");
        form.actions.get().actions.clear();
        renderer.ensureAnimator(0F);
        MCEntity target = new MCEntity(MinecraftClient.getInstance().player);
        animator.update(target);
        model.model.resetPose();
        animator.applyActions(target, model, 0.5F);
        model.model.resetPose();
        animator.applyActionsInUI(target, model, 0.5F);
        require(ControllerContext.number(animator.controllerContext(true).get("v.is_paperdoll")) == 1D, "Inventory did not select its paperdoll context");
        require(ControllerContext.number(animator.controllerContext(false).get("v.is_paperdoll")) == 0D, "Inventory contaminated the world controller");
        for (String language : new String[] {"en_us", "es_es", "zh_cn", "es_es"})
        {
            BBSModClient.reloadLanguage(language);
            require(!UIKeys.ACTIONS_SMOOTH.get().startsWith("bbs."), "Missing translated transition label: " + language);
        }
        for (Animation animation : model.animations.getAll())
        {
            require(animation.getLengthInTicks() >= 0, "Negative animation duration");
        }
        this.checkItemDuration(target, model);
        this.checkWalkingHead();
        this.checkFormPreviewClock(model);
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIScreen.open(dashboard);
        dashboard.openProject(ContentType.MODELS, id);
        dashboard.overlay.removeAll();
        UIModelSettingsPanel panel = dashboard.getPanel(UIModelSettingsPanel.class);
        Method activate = UIModelSettingsPanel.class.getDeclaredMethod("activateProperties", String.class);
        activate.setAccessible(true);
        activate.invoke(panel, "animations");
        System.out.println("PASS: 629 Steve animations, model inheritance, form overrides, editor callbacks, independent inventory context and client language switching");
    }

    private void checkFormPreviewClock(ModelInstance model) throws Exception
    {
        UIPickableFormRenderer preview = new UIPickableFormRenderer(null);
        preview.updatable();
        ModelForm form = new ModelForm();
        int[] updates = {0};
        form.setRenderer(new ModelFormRenderer(form)
        {
            @Override
            public void tick(IEntity entity)
            {
                updates[0]++;
            }
        });
        preview.form = form;
        Field field = UIFormRenderer.class.getDeclaredField("clock");
        field.setAccessible(true);
        PreviewTickClock clock = (PreviewTickClock) field.get(preview);
        Method update = UIPickableFormRenderer.class.getDeclaredMethod("update");
        update.setAccessible(true);
        UIContext frozen = new UIContext(null);
        frozen.setTransition(0F);
        long start = 1_000_000_000L;
        clock.advance(start);
        for (int frame = 1; frame <= 240; frame++)
        {
            int ticks = clock.advance(start + Math.round(frame * 1_000_000_000D / 120D));
            for (int i = 0; i < ticks; i++) update.invoke(preview);
            require(Math.abs(preview.getPreviewTick(frozen) - frame / 6F) < 0.0001F, "Form preview follows the paused world's clock");
        }
        require(updates[0] == 40 && preview.getEntity().getAge() == 40, "Form preview advances at the wrong speed");
        preview.setTarget(new MCEntity(MinecraftClient.getInstance().player));
        update.invoke(preview);
        require(updates[0] == 40, "Model block was ticked by both the world and its editor");
        System.out.println("PASS: form editor clock with frozen world interpolation, 40 ticks in 2 seconds, no duplicate live block ticks");
    }

    private void checkStudioIdle() throws Exception
    {
        UIModelSettingsPanel panel = BBSModClient.getDashboard().getPanel(UIModelSettingsPanel.class);
        Field viewport = UIModelSettingsPanel.class.getDeclaredField("preview");
        viewport.setAccessible(true);
        Object studio = viewport.get(panel);
        Field instance = studio.getClass().getDeclaredField("preview");
        instance.setAccessible(true);
        ModelInstance model = (ModelInstance) instance.get(studio);
        if (model == null) return;
        if (this.studioTicks == 0)
        {
            Method action = studio.getClass().getDeclaredMethod("previewAction", String.class);
            action.setAccessible(true);
            action.invoke(studio, "idle");
        }
        require(model.animationController != null, "Studio clone lost the animation controller");
        float y = ((Model) model.model).getGroup("low_body").current.translate.y;
        this.studioMinimum = Math.min(this.studioMinimum, y);
        this.studioMaximum = Math.max(this.studioMaximum, y);
        if (++this.studioTicks == 60)
        {
            require(this.studioMaximum - this.studioMinimum > 0.01F, "Idle remained frozen in the rendered model editor");
            System.out.println("PASS: live studio idle motion range=" + (this.studioMaximum - this.studioMinimum));
            this.stopFixture();
        }
    }

    private void stopFixture()
    {
        if (!Boolean.getBoolean("bbs.fixture.exit")) return;
        if (Iris.getIrisConfig().areShadersEnabled() != this.originalShaders) IrisUtils.toggleShaders();
        MinecraftClient.getInstance().scheduleStop();
    }

    private void checkWalkingHead()
    {
        for (String character : List.of("steve", "alex"))
        {
            ModelInstance model = BBSModClient.getModels().loadModel("player/" + character + "_as112_experimental");
            require(model != null, "Missing walking fixture: " + character);
            for (boolean sneaking : new boolean[] {false, true})
            {
                for (double direction : new double[] {0D, 90D, 180D, -90D})
                {
                    int[] age = {0};
                    double dx = -Math.sin(Math.toRadians(direction)) * 0.2158D;
                    double dz = Math.cos(Math.toRadians(direction)) * 0.2158D;
                    IEntity entity = (IEntity) Proxy.newProxyInstance(IEntity.class.getClassLoader(), new Class<?>[] {IEntity.class}, (proxy, method, arguments) ->
                    {
                        return switch (method.getName())
                        {
                            case "getPlayerAnimationState" -> PlayerAnimationState.DEFAULT;
                            case "getVelocity" -> new Vec3d(dx, 0D, dz);
                            case "getEquipmentStack" -> ItemStack.EMPTY;
                            case "getExtraVariables", "getPrevExtraVariables" -> new float[10];
                            case "isOnGround" -> true;
                            case "isSneaking" -> sneaking;
                            case "getAge" -> age[0];
                            case "getX" -> age[0] * dx;
                            case "getPrevX" -> (age[0] - 1) * dx;
                            case "getZ" -> age[0] * dz;
                            case "getPrevZ" -> (age[0] - 1) * dz;
                            default -> method.getReturnType() == float.class ? (Object) 0F
                                : method.getReturnType() == double.class ? (Object) 0D
                                : method.getReturnType() == int.class ? (Object) 0
                                : method.getReturnType() == boolean.class ? (Object) false : null;
                        };
                    });
                    Animator animator = new Animator();
                    animator.setup(model, model.actions, false);
                    double maximum = 0D;
                    for (int tick = 0; tick < 120; tick++)
                    {
                        age[0] = tick;
                        animator.update(entity);
                        for (float partial : new float[] {0F, 0.5F, 1F})
                        {
                            model.model.resetPose();
                            animator.applyActions(entity, model, partial);
                            Map<String, CubicRenderer.PivotFrame> frames = new LinkedHashMap<>();
                            CubicRenderer.collectPivotFrames((Model) model.model, Set.of("head"), frames);
                            Vector3f forward = frames.get("head").worldRotation().transform(new Vector3f(0F, 0F, -1F));
                            if (tick > 20) maximum = Math.max(maximum, Math.abs(Math.toDegrees(Math.asin(Math.max(-1D, Math.min(1D, forward.y))))));
                        }
                    }
                    require(maximum < (sneaking ? 22D : 12D), "Rendered head falls while walking: " + character + "/" + sneaking + "/" + direction + ": " + maximum);
                    System.out.println("PASS rendered walking head: " + character + ", sneaking=" + sneaking + ", direction=" + direction + ", maximum pitch=" + maximum);
                }
            }
        }
    }

    private void checkItemDuration(MCEntity target, ModelInstance model)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        ItemStack previous = player.getMainHandStack();
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        try
        {
            player.setStackInHand(Hand.MAIN_HAND, crossbow);
            target.setPlayerAnimationState(new PlayerAnimationState("STANDING",
                PlayerAnimationState.USING_ITEM, 20, 0, 0, 0F, 0F, 0F));
            PlayerControllerQueries queries = new PlayerControllerQueries(new MapType());
            queries.bind(target, model.getModel(), 0F);
            double duration = CrossbowItem.getPullTime(crossbow, player);
            require(ControllerContext.number(queries.apply("main_hand_item_max_duration", List.of())) == duration, "Crossbow charge duration is in the wrong units");
            require(ControllerContext.number(queries.apply("main_hand_item_use_duration", List.of())) == 20D, "Legacy use duration must stay in ticks");
            require(ControllerContext.number(queries.apply("item_in_use_duration", List.of())) == 1D, "Modern item use duration must stay in seconds");
            ControllerContext context = new ControllerContext();
            context.queries(queries);
            context.animationTime = 0.5D;
            double time = new ControllerScript("q.anim_time+q.delta_time/(q.main_hand_item_max_duration*0.036)").number(context);
            require(Math.abs(time - (0.5D + 0.05D / (duration * 0.036D))) < 0.00001D, "Imported charge clock does not match the item's charge duration");
            System.out.println("PASS: item use query units and imported crossbow charge clock");
        }
        finally
        {
            target.setPlayerAnimationState(null);
            player.setStackInHand(Hand.MAIN_HAND, previous);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
