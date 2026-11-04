import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionPlayback;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.AnimationBlend;
import mchorse.bbs_mod.cubic.animation.AnimationConfigResolver;
import mchorse.bbs_mod.cubic.animation.AnimationPoseMixer;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.models.editor.ModelSettings;

import java.util.LinkedHashMap;
import java.util.Map;

/** Numerical regressions for interruption, independent bones, fractional fades and persistence. */
public class AnimationControllerCheck
{
    public static void main(String[] args)
    {
        AnimationBlend<String> blend = new AnimationBlend<>();
        blend.transition("idle", 0F, false);
        blend.transition("walk", 4F, false);
        blend.update();
        Map<String, Float> before = blend.weights(0F);
        blend.transition("sprint", 4F, false);
        require(before.equals(blend.weights(0F)), "Interruption changed the visible weights");
        blend.update();
        require(blend.weights(0F).size() == 3, "An interrupted source was discarded");
        close(blend.weights(0F).values().stream().reduce(0F, Float::sum), 1F, "Weights are not normalized");
        for (int i = 0; i < 4; i++) blend.update();
        require(blend.weights(0F).equals(Map.of("sprint", 1F)), "Outgoing sources were retained forever");
        blend.transition(null, 0.5F, true);
        close(blend.weights(0.25F).get("sprint"), 0.5F, "Fractional exit is not smooth");
        blend.update();
        require(blend.weights(0F).isEmpty(), "Exit did not release the layer");

        MolangParser parser = new MolangParser();
        MolangHelper.registerVars(parser);
        Model model = new Model(parser);
        ModelGroup left = new ModelGroup("left");
        ModelGroup right = new ModelGroup("right");
        model.topGroups.add(left);
        model.topGroups.add(right);
        model.initialize();
        Animation a = animation("a", "left", 10F, parser);
        Animation b = animation("b", "right", 20F, parser);
        ActionConfig config = new ActionConfig();
        config.bones = "left,missing";
        ActionPlayback first = new ActionPlayback(a, config, true);
        ActionPlayback second = new ActionPlayback(b, new ActionConfig(), true);
        Map<ActionPlayback, Float> weights = new LinkedHashMap<>();
        weights.put(first, 0.5F);
        weights.put(second, 0.5F);
        AnimationPoseMixer mixer = new AnimationPoseMixer();
        mixer.apply(null, model, weights, 0F, true);
        close(left.current.translate.x, 5F, "The other arm stole the left mask weight");
        close(right.current.translate.x, 10F, "The right arm has an incorrect weight");
        model.resetPose();
        weights.clear();
        weights.put(first, 0.25F);
        mixer.apply(null, model, weights, 0F, true);
        close(left.current.translate.x, 2.5F, "Item exit snapped back to the base pose");

        config = new ActionConfig("a");
        config.fade = 0.5F;
        config.fadeOut = 1.5F;
        config.smooth = true;
        config.syncGroup = "steps";
        first = new ActionPlayback(a, config.copy(), true);
        first.fadeIn();
        close(first.getFadeFactor(0.25F), 0.5F, "Fractional fade was truncated");
        first.update();
        require(!first.isFading(), "Fractional fade did not finish");
        second = new ActionPlayback(b, config.copy(), true);
        second.syncFrom(first);
        close(first.getTick(0F) / 40F, second.getTick(0F) / 40F, "Step phases differ");
        config.speed = -3F;
        second.configure(config);
        for (int i = 0; i < 50; i++) second.update();
        require(second.getTick(0.5F) >= 0F && second.getTick(0.5F) < 40F, "Reverse looping escaped its bounds");

        ActionsConfig defaults = new ActionsConfig();
        defaults.actions.put("idle", new ActionConfig("b"));
        ActionsConfig overrides = new ActionsConfig();
        overrides.actions.put("idle", new ActionConfig("idle"));
        ActionsConfig restored = new ActionsConfig();
        restored.fromData(overrides.toData());
        require(ActionsConfig.resolve(defaults, restored).getConfig("idle").name.equals("idle"),
            "An explicit default was lost while overriding the model");
        AnimationConfigResolver resolver = new AnimationConfigResolver();
        ActionsConfig cached = resolver.resolve(defaults, overrides);
        require(resolver.resolve(defaults, overrides) == cached, "Unchanged render passes allocated a new action library");
        overrides.getConfig("idle").speed = 2F;
        require(resolver.resolve(defaults, overrides) != cached, "In-place configuration edits were not detected");
        ModelSettings settings = new ModelSettings("test");
        MapType original = new MapType();
        original.putString("unknown", "keep");
        settings.fromData(original);
        settings.actions.get().actions.put("running", config);
        ModelSettings roundTrip = new ModelSettings("test");
        roundTrip.fromData(settings.toData());
        require(roundTrip.actions.get().getConfig("running").equals(config), "Model action settings did not round-trip");
        require(roundTrip.toData().asMap().getString("unknown").equals("keep"), "Unknown model metadata was discarded");
        System.out.println("PASS: interrupted blends, masked layers, fractional fades, step synchronization, reverse loops and model overrides");
    }

    private static Animation animation(String id, String bone, float x, MolangParser parser)
    {
        Animation animation = new Animation(id, parser);
        animation.setLength(2D);
        AnimationPart part = new AnimationPart(parser);
        part.x.insert(0F, new MolangValue(parser, new Constant(x)));
        animation.parts.put(bone, part);
        return animation;
    }

    private static void close(float actual, float expected, String message)
    {
        require(Math.abs(actual - expected) < 0.0001F, message + ": " + actual);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
