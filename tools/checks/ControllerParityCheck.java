import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.animation.ControllerBoneTransforms;
import mchorse.bbs_mod.cubic.animation.ControllerPosePass;
import mchorse.bbs_mod.cubic.animation.controller.ControllerAttachmentModel;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerLayerMixer;
import mchorse.bbs_mod.cubic.animation.controller.ControllerMolangParser;
import mchorse.bbs_mod.cubic.animation.controller.ControllerPoseEvaluator;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime;
import mchorse.bbs_mod.cubic.animation.controller.ControllerScript;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.PlayerControllerQueries;

import org.joml.Quaternionf;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Numeric Bedrock contracts rather than a no-crash or FPS smoke test. */
public class ControllerParityCheck
{
    public static void main(String[] args) throws Exception
    {
        ControllerContext context = new ControllerContext();
        close(new ControllerScript("v.value=7;v.value+2;").number(context), 0D, "Complex expression implicitly returned its last statement");
        close(ControllerContext.number(context.get("v.value")), 7D, "Complex expression lost its side effect");
        close(new ControllerScript("return v.value+2;").number(context), 9D, "Explicit return changed");
        close(new ControllerScript("2+3").number(context), 5D, "Simple expression lost its implicit result");
        ControllerContext owner = new ControllerContext();
        owner.set("v.use", 0.75D);
        context.set("c.owning_entity", owner);
        close(new ControllerScript("c.owning_entity->v.use").number(context), 0.75D, "Attachable owner lookup failed");
        close(new ControllerScript("context.owning_entity->v.use").number(context), 0.75D, "Context alias failed");

        ControllerMolangParser parser = new ControllerMolangParser();
        parser.bind(context);
        AnimationPart correction = new AnimationPart(parser);
        correction.fromData(DataToString.mapFromString("""
            {"rotate":[[0,"linear",0,"-this+80",0]]}
            """));
        float[] accumulated = ControllerLayerMixer.identity();
        accumulated[4] = 30F;
        float[] correctionPose = ControllerPoseEvaluator.sample(correction, 0F, context, accumulated);
        close(accumulated[4] + correctionPose[4], 80D, "Aim cancellation did not read the accumulated channel");
        close(context.channelValue, 0D, "Channel state escaped expression evaluation");
        List<ControllerRuntime.Sample> branches = List.of(
            new ControllerRuntime.Sample("base", 0D, 0D, 1F, 0D, null, List.of(), "base", 1F),
            new ControllerRuntime.Sample("aim_a", 0D, 0D, 1F, 0D, null, List.of(new ControllerRuntime.Fade(1L, 0.1D, 0.2F, false, false, false)), "a", 1F),
            new ControllerRuntime.Sample("aim_b", 0D, 0D, 1F, 0D, null, List.of(new ControllerRuntime.Fade(1L, 0.1D, 0.2F, true, false, false)), "b", 1F));
        Map<String, float[]> mixed = new ControllerPoseEvaluator().evaluate(branches, 0F, (sample, pose) ->
        {
            float[] value = ControllerLayerMixer.identity();
            value[4] = sample.animation().equals("base") ? 30F
                : (sample.animation().equals("aim_a") ? 80F : 120F) - pose.get("arm")[4];
            return Map.of("arm", value);
        });
        close(mixed.get("arm")[4], 100D, "Outgoing and incoming aim states did not get independent accumulated channels");
        close(ControllerContext.number(new PlayerControllerQueries(new MapType(), true).apply("is_in_ui", List.of())), 1D, "UI queries require a world entity");

        Model model = new Model(parser);
        model.fromData(DataToString.mapFromString("""
            {"groups":{"body":{"origin":[0,12,0]},"head":{"parent":"body","origin":[0,24,0]}}}
            """));
        model.initialize();
        model.getBone("head").getBoneTransform().translate.y += 100F;
        PlayerControllerQueries queries = new PlayerControllerQueries(new MapType());
        queries.bind(null, model, 0F);
        /* Bone queries also work in a fresh thumbnail without an entity. */
        Map<?, ?> pivot = (Map<?, ?>) queries.apply("bone_origin", List.of("head"));
        close(ControllerContext.number(pivot.get("y")), 24D, "bone_origin returned an animated translation");
        float[] body = ControllerLayerMixer.identity();
        body[4] = 45F;
        float[] head = ControllerLayerMixer.identity();
        ControllerBoneTransforms.entityRotation(model.getBone("head"), Map.of("body", body), head);
        Quaternionf global = ControllerBoneTransforms.matrix(model.getBone("head"), Map.of("body", body, "head", head)).getUnnormalizedRotation(new Quaternionf());
        close(Math.abs(global.w), 1D, "Entity-relative head rotation inherited body yaw twice");
        body = ControllerLayerMixer.identity();
        body[3] = 33F;
        head = ControllerLayerMixer.identity();
        Map<String, float[]> finalPose = Map.of("body", body, "head", head);
        ControllerBoneTransforms.resolveEntityRotations(Map.of("head", model.getBone("head")), finalPose, Map.of("head", 2F));
        global = ControllerBoneTransforms.matrix(model.getBone("head"), finalPose).getUnnormalizedRotation(new Quaternionf());
        close(Math.abs(global.w), 1D, "Late torso tilt or overlapping relative layers pulled the head down");
        head = ControllerLayerMixer.identity();
        finalPose = Map.of("body", body, "head", head);
        ControllerBoneTransforms.resolveEntityRotations(Map.of("head", model.getBone("head")), finalPose, Map.of("head", 0.5F));
        close(head[3], -16.5D, "Entity-relative compensation ignored the fade weight");

        ControllerRuntime delayed = new ControllerRuntime(new ControllerProfile(DataToString.mapFromString("""
            {"scripts":{"animate":["clip"]},"clips":{"clip":{"name":"clip","duration":1,"loop":true,"start_delay":0.1,"timeline":{"0":"v.event=v.event+1;"}}}}
            """)));
        delayed.tick();
        if (!delayed.samples(0F).isEmpty()) throw new AssertionError("Start delay was ignored");
        for (int i = 0; i < 4; i++) delayed.tick();
        close(ControllerContext.number(delayed.context.get("v.event")), 1D, "Delayed zero-time event was lost or repeated");
        if (args.length > 0) attachments(Path.of(args[0]));
        System.out.println("PASS: Molang results, owner references, accumulated aim channels, rest pivots, relative rotation and delayed events");
    }

    private static void attachments(Path folder) throws Exception
    {
        MapType data = DataToString.mapFromString(Files.readString(folder.resolve("controllers.bbs.json")));
        ControllerProfile profile = new ControllerProfile(data);
        try (InputStream stream = Files.newInputStream(folder.resolve("model.bbs.json")))
        {
            CubicLoader.LoadingInfo loaded = new CubicLoader().load(profile.parser, stream, "parity");
            for (Map.Entry<String, String> alias : loaded.animations.aliases.entrySet())
            {
                if (loaded.animations.get(alias.getKey()) != loaded.animations.get(alias.getValue())) throw new AssertionError("Legacy clip reference broke: " + alias);
            }
        }
        for (String identifier : profile.attachments.keySet())
        {
            for (boolean ui : new boolean[] {false, true})
            {
                for (String hand : List.of("main_hand", "off_hand"))
                {
                    ControllerAttachmentModel model = new ControllerAttachmentModel(profile.attachments.get(identifier));
                    if (!model.getAnimationController().parser.failures().isEmpty()) throw new AssertionError(model.getAnimationController().parser.failures());
                    ControllerPosePass pass = new ControllerPosePass(model.getAnimationController(), ui);
                    pass.owner(new ControllerContext(), hand);
                    pass.runtime.context.queries((name, values) -> switch (name)
                    {
                        case "is_alive", "is_attached", "is_pack_setting_enabled" -> 1D;
                        case "is_in_ui" -> ui ? 1D : 0D;
                        case "main_hand_item_max_duration" -> 1.25D;
                        default -> 0D;
                    });
                    for (int tick = 0; tick < 80; tick++)
                    {
                        pass.runtime.tick();
                        model.getModel().resetPose();
                        pass.apply(null, model, 0.5F);
                        for (String bone : model.getModel().getAllGroupKeys())
                        {
                            if (!ControllerBoneTransforms.currentMatrix(model.getModel().getBone(bone)).isFinite()) throw new AssertionError(identifier + "/" + bone);
                        }
                    }
                }
            }
            System.out.println("PASS attachment: " + identifier + " both hands, world/UI");
        }
    }

    private static void close(double actual, double expected, String message)
    {
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > 0.0001D) throw new AssertionError(message + ": " + actual + " != " + expected);
    }
}
