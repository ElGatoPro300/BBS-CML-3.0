import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionPlayback;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Regression checks for action-track configuration changes without advancing a game tick. */
public final class ActionTrackCheck implements BBSAddonMod
{
    public static void main(String[] args)
    {
        Animations animations = new Animations(null);
        for (String name : new String[] {"idle", "running", "swipe", "alternate"})
        {
            Animation animation = new Animation(name, null);
            animation.setLength(2D);
            animations.add(animation);
        }
        IModelInstance model = new IModelInstance()
        {
            @Override
            public IModel getModel()
            {
                return null;
            }
            @Override
            public Pose getSneakingPose()
            {
                return null;
            }
            @Override
            public Animations getAnimations()
            {
                return animations;
            }
        };
        Animator animator = new Animator();
        ActionsConfig config = new ActionsConfig();
        animator.setup(model, config, false);
        ActionPlayback original = animator.active;
        config.actions.put("idle", new ActionConfig("alternate"));
        animator.setup(model, config, true);
        require(animator.active == animator.idle && animator.active != original,
            "Paused action track kept the previous active animation");
        require(animator.active.action.id.equals("alternate"), "New animation was not selected");
        config.actions.clear();
        animator.setup(model, config, true);
        require(animator.active == animator.idle && animator.active.action.id.equals("idle"),
            "Backward seek did not restore the previous action mapping");
        animator.setActiveAction(animator.running);
        config.actions.put("running", new ActionConfig("alternate"));
        animator.setup(model, config, true);
        require(animator.active == animator.running, "Running slot lost its active binding");
        config.actions.put("running", new ActionConfig(""));
        animator.setup(model, config, true);
        require(animator.active == null, "Disabled action continued playing its previous animation");
        animator.applyActions(null, model, 0F);
        config.actions.remove("running");
        animator.setup(model, config, true);
        require(animator.active == animator.running, "Restoring a disabled slot lost its identity");
        ActionPlayback running = animator.running;
        running.update();
        float tick = running.getTick(0F);
        ActionConfig speed = new ActionConfig("running");
        speed.speed = 2F;
        config.actions.put("running", speed);
        animator.setup(model, config, true);
        require(animator.running == running && running.getTick(0F) == tick,
            "Speed-only edit restarted the animation");
        speed.speed = 3F;
        require(running.config.speed == 2F, "Playback retained a mutable keyframe configuration");
        running.update();
        require(running.getTick(0F) == tick + 2F, "Speed change was not applied");
        running.fadeIn();
        running.update();
        ActionConfig shortFade = new ActionConfig("running");
        shortFade.fade = 1F;
        config.actions.put("running", shortFade);
        animator.setup(model, config, true);
        float factor = running.getFadeFactor(0F);
        require(Float.isFinite(factor) && factor >= 0F && factor <= 1F,
            "Editing fade duration produced an invalid transition weight");
        shortFade.fade = 0F;
        animator.setup(model, config, true);
        require(!running.isFading(), "Zero-duration transition retained its previous fade clock");
        animator.active = null;
        animator.lastActive = running;
        animator.applyActions(null, model, 0F);
        animator.addAction(animator.swipe);
        config.actions.put("swipe", new ActionConfig("alternate"));
        animator.setup(model, config, true);
        require(animator.actions.size() == 1 && animator.actions.get(0) == animator.swipe,
            "Secondary action kept its previous animation");
        config.actions.put("swipe", new ActionConfig(""));
        animator.setup(model, config, true);
        require(animator.actions.isEmpty(), "Disabled secondary action was retained");
        Animations customAnimations = new Animations(null);
        customAnimations.add(animations.get("alternate"));
        IModelInstance customModel = new IModelInstance()
        {
            @Override
            public IModel getModel()
            {
                return null;
            }
            @Override
            public Pose getSneakingPose()
            {
                return null;
            }
            @Override
            public Animations getAnimations()
            {
                return customAnimations;
            }
        };
        Animator custom = new Animator();
        custom.setup(customModel, new ActionsConfig(), false);
        ActionsConfig mapped = new ActionsConfig();
        mapped.actions.put("idle", new ActionConfig("alternate"));
        custom.setup(customModel, mapped, true);
        require(custom.active != null && custom.active == custom.idle,
            "A model without a default idle animation ignored its first mapped keyframe");
        System.out.println("PASS: paused action bindings, backward seek, speed, fade, disabled and secondary actions");
        checkCrossFade(animations);
    }

    private static void checkCrossFade(Animations animations)
    {
        List<String> applied = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        IModel armature = (IModel) Proxy.newProxyInstance(IModel.class.getClassLoader(), new Class<?>[] {IModel.class},
            (proxy, method, args) ->
            {
                if (method.getName().equals("getAllGroupKeys")) return Set.of();
                if (method.getName().equals("apply"))
                {
                    applied.add(((Animation) args[1]).id);
                    weights.add((Float) args[3]);
                }
                return null;
            });
        IModelInstance model = new IModelInstance()
        {
            @Override
            public IModel getModel()
            {
                return armature;
            }

            @Override
            public Pose getSneakingPose()
            {
                return null;
            }

            @Override
            public Animations getAnimations()
            {
                return animations;
            }
        };
        Animator animator = new Animator();
        ActionsConfig config = new ActionsConfig();
        config.actions.put("idle", new ActionConfig("running"));
        animator.setup(model, config, false);
        ActionPlayback outgoing = animator.active;
        ActionConfig incoming = new ActionConfig("idle");
        incoming.fade = 8F;
        config.actions.put("idle", incoming);
        animator.setup(model, config, true);
        require(animator.lastActive == outgoing && animator.active.isFading(),
            "Action-track replacement discarded the outgoing animation or skipped fade-in");
        animator.applyActions(null, model, 0F);
        require(applied.equals(List.of("running")) && weights.equals(List.of(1F)),
            "Cross-fade did not start at the outgoing pose");
        for (int tick = 0; tick < 4; tick++)
        {
            animator.tickActions();
        }
        applied.clear();
        weights.clear();
        animator.setup(model, config, true);
        animator.applyActions(null, model, 0F);
        require(applied.equals(List.of("running", "idle")) && weights.equals(List.of(1F, 0.5F)),
            "Refreshing the track restarted or interrupted its cross-fade");
        for (int tick = 0; tick < 4; tick++)
        {
            animator.tickActions();
        }
        applied.clear();
        weights.clear();
        animator.applyActions(null, model, 0F);
        require(applied.equals(List.of("idle")) && weights.equals(List.of(1F)),
            "Cross-fade did not finish at the incoming pose");
        incoming = new ActionConfig("alternate");
        incoming.fade = 0F;
        config.actions.put("idle", incoming);
        animator.setup(model, config, true);
        applied.clear();
        weights.clear();
        animator.applyActions(null, model, 0F);
        require(applied.equals(List.of("alternate")) && weights.equals(List.of(1F)),
            "Zero fade did not switch animations immediately");
        System.out.println("PASS: action-track cross-fade weights, duration, refresh and zero fade");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() ->
        {
            try
            {
                main(new String[0]);
                checkClientTrack();
                System.out.println("PASS: action track client interpolation, round-trip save, cursor and editor callbacks");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: action track client regression");
                error.printStackTrace();
            }
        }));
    }

    private static void checkClientTrack()
    {
        Animations animations = new Animations(null);
        for (String name : new String[] {"idle", "alternate"})
        {
            Animation animation = new Animation(name, null);
            animation.setLength(2D);
            animations.add(animation);
        }
        ModelInstance model = new ModelInstance("action-track-check", null, animations, null);
        ModelForm form = new ModelForm();
        ModelFormRenderer renderer = new ModelFormRenderer(form)
        {
            @Override
            public ModelInstance getModel()
            {
                return model;
            }
        };
        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<ActionsConfig> channel = properties.getOrCreate(form, "actions");
        ActionsConfig alternate = new ActionsConfig();
        alternate.actions.put("idle", new ActionConfig("alternate"));
        channel.insert(0F, new ActionsConfig());
        channel.insert(10F, alternate);
        FormProperties restored = new FormProperties("properties");
        restored.fromData(properties.toData());
        for (int tick : new int[] {0, 9, 10, 11, 30, 5, 10, 0})
        {
            restored.applyProperties(form, tick);
            renderer.ensureAnimator(0F);
            Animator animator = (Animator) renderer.getAnimator();
            String expected = tick < 10 ? "idle" : "alternate";
            require(animator.active != null && animator.active.action.id.equals(expected),
                "Saved action track sampled the wrong animation at tick " + tick);
        }
        restored.applyProperties(form, 10F);
        renderer.ensureAnimator(0F);
        Animator original = (Animator) renderer.getAnimator();
        ActionsConfig edited = form.actions.get();
        UIActionsConfigEditor editor = new UIActionsConfigEditor(() -> {}, () -> {});
        editor.setConfigs(edited, List.of("alternate", "idle"), List.of("idle"));
        editor.animations.list.setCurrent("idle");
        editor.animations.list.callback.accept(List.of("idle"));
        renderer.ensureAnimator(0F);
        require(renderer.getAnimator() == original, "An edit replaced the animator session");
        require(original.active.action.id.equals("idle"), "Editor callback did not refresh paused playback");
        restored.resetProperties(form);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
