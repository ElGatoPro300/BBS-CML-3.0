import mchorse.bbs_mod.cubic.CubicModelAnimator;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerControllerQueries;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Exercises the exact null-entity entrypoint used by palette thumbnails, without a window. */
public class ControllerPreviewRegressionCheck
{
    private record Instance(Model model, Animations animations, ControllerProfile profile) implements IModelInstance
    {
        @Override
        public IModel getModel()
        {
            return this.model;
        }

        @Override
        public Animations getAnimations()
        {
            return this.animations;
        }

        @Override
        public Pose getSneakingPose()
        {
            return new Pose();
        }

        @Override
        public ControllerProfile getAnimationController()
        {
            return this.profile;
        }
    }

    public static void main(String[] args)
    {
        ControllerProfile profile = new ControllerProfile(DataToString.mapFromString("""
            {"scripts":{"initialize":["v.booted=1;"],"animate":["idle"]},
             "clips":{"idle":{"name":"idle","duration":1,"loop":true}}}
            """));
        Model model = new Model(profile.parser);
        model.topGroups.add(new ModelGroup("head"));
        model.initialize();
        Animations animations = new Animations(profile.parser);
        animations.fromData(DataToString.mapFromString("""
            {"idle":{"duration":1,"groups":{"head":{"rotate":[[0,"linear","query.head_pitch",0,0]]}}}}
            """));
        Instance instance = new Instance(model, animations, profile);
        ActionsConfig actions = new ActionsConfig();
        actions.actions.put("idle", new ActionConfig("idle"));
        Animator animator = new Animator();
        animator.setup(instance, actions, false);
        for (int i = 0; i < 60; i++)
        {
            model.resetPose();
            animator.applyActions(null, instance, i % 10 / 10F);
        }
        if (!model.getGroup("head").current.rotate.isFinite()) throw new AssertionError("Invalid thumbnail pose");

        Map<String, Object> input = new HashMap<>();
        input.put("getPlayerAnimationState", PlayerAnimationState.DEFAULT);
        input.put("getVelocity", Vec3d.ZERO);
        IEntity entity = (IEntity) Proxy.newProxyInstance(IEntity.class.getClassLoader(), new Class<?>[] {IEntity.class}, (proxy, method, arguments) ->
        {
            if (input.containsKey(method.getName())) return input.get(method.getName());
            Class<?> result = method.getReturnType();
            if (result == float.class) return 0F;
            if (result == double.class) return 0D;
            if (result == int.class) return 0;
            if (result == boolean.class) return false;
            return null;
        });
        PlayerControllerQueries queries = new PlayerControllerQueries(DataToString.mapFromString("{}"));
        for (float yaw : new float[] {0F, 90F, 180F, -90F})
        {
            input.put("getPrevBodyYaw", yaw);
            input.put("getBodyYaw", yaw);
            input.put("getPrevHeadYaw", yaw);
            input.put("getHeadYaw", yaw);
            queries.bind(entity, model, 0.5F);
            close(queries.apply("head_y_rotation", List.of(0D)), yaw, "World head rotation was made relative to the body");
            close(queries.apply("head_yaw", List.of()), 0D, "BBS relative head rotation changed");
        }
        input.put("getPrevBodyYaw", 179F);
        input.put("getBodyYaw", -179F);
        input.put("getPrevHeadYaw", 179F);
        input.put("getHeadYaw", -179F);
        queries.bind(entity, model, 0.5F);
        close(queries.apply("body_y_rotation", List.of()), 180D, "Rotation interpolated through zero at the wrap boundary");
        close(queries.apply("yaw_speed", List.of()), 40D, "Yaw wrap produced a full-turn velocity spike");
        int[] evaluations = {0};
        AnimationPart part = new AnimationPart(profile.parser);
        part.x.insert(0F, new MolangExpression(profile.parser)
        {
            @Override
            public double get()
            {
                evaluations[0]++;
                return 3D;
            }
        });
        Transform sampled = new Transform();
        CubicModelAnimator.sample(part, 10F, sampled);
        close(sampled.translate.x, 3D, "Direct bone sampling changed the transform");
        if (evaluations[0] != 1) throw new AssertionError("A single-key expression was evaluated " + evaluations[0] + " times per sample");
        System.out.println("PASS: fresh palette thumbnails without an entity, cardinal world/relative rotations, fractional turns and yaw wrap");
    }

    private static void close(Object actual, double expected, String message)
    {
        if (!(actual instanceof Number) || Math.abs(((Number) actual).doubleValue() - expected) > 0.0001D) throw new AssertionError(message + ": " + actual);
    }
}
