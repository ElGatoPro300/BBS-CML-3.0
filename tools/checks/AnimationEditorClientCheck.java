import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import net.irisshaders.iris.Iris;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Run with tools/check_java_fixture.py AnimationEditorClientCheck --client. */
public class AnimationEditorClientCheck implements BBSAddonMod
{
    private int ticks;
    private boolean started;
    private boolean checked;

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (client.getOverlay() != null) return;
            if (!this.started)
            {
                this.started = true;
                Iris.getIrisConfig().setShadersEnabled(false);
                client.createIntegratedServerLoader().createAndStart("animation-controller-fixture",
                    new LevelInfo("animation-controller-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null) return;
            if (this.checked)
            {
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
        require(model != null && model.animations.animations.size() == 624, "Imported Steve animations did not load");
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
        require(animator.idle.action.id.equals("as112/bob"), "Model defaults were ignored");
        form.actions.get().actions.put("idle", new ActionConfig("as112/walk"));
        renderer.ensureAnimator(0F);
        require(animator.idle.action.id.equals("as112/walk"), "Form did not override its model defaults");
        for (String language : new String[] {"en_us", "es_es", "zh_cn", "es_es"})
        {
            BBSModClient.reloadLanguage(language);
            require(!UIKeys.ACTIONS_SMOOTH.get().startsWith("bbs."), "Missing translated transition label: " + language);
        }
        for (Animation animation : model.animations.getAll())
        {
            require(animation.getLengthInTicks() >= 0, "Negative animation duration");
        }
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIScreen.open(dashboard);
        dashboard.openProject(ContentType.MODELS, id);
        dashboard.overlay.removeAll();
        UIModelSettingsPanel panel = dashboard.getPanel(UIModelSettingsPanel.class);
        Method activate = UIModelSettingsPanel.class.getDeclaredMethod("activateProperties", String.class);
        activate.setAccessible(true);
        activate.invoke(panel, "animations");
        System.out.println("PASS: 624 Steve animations, model inheritance, form overrides, editor callbacks and client language switching");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
