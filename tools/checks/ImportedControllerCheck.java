import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.ControllerBoneTransforms;
import mchorse.bbs_mod.cubic.animation.ControllerPosePass;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.google.gson.GsonBuilder;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Exercises private assets headlessly; the pack itself is never included in the repository. */
public class ImportedControllerCheck
{
    private record Instance(CubicLoader.LoadingInfo info, ControllerProfile controller) implements IModelInstance
    {
        @Override
        public IModel getModel()
        {
            return this.info.model;
        }
        @Override
        public Animations getAnimations()
        {
            return this.info.animations;
        }
        @Override
        public Pose getSneakingPose()
        {
            return new Pose();
        }
        @Override
        public ControllerProfile getAnimationController()
        {
            return this.controller;
        }
    }

    public static void main(String[] args) throws Exception
    {
        Path folder = Path.of(args.length == 0 ? "build/controller-model-validation" : args[0]);
        ControllerProfile profile = new ControllerProfile(DataToString.mapFromString(Files.readString(folder.resolve("controllers.bbs.json"))));
        CubicLoader.LoadingInfo loaded;
        try (InputStream stream = Files.newInputStream(folder.resolve("model.bbs.json")))
        {
            loaded = new CubicLoader().load(profile.parser, stream, "player/controller-check");
        }
        if (!profile.parser.failures().isEmpty()) throw new AssertionError("Rejected expressions: " + profile.parser.failures());
        Instance instance = new Instance(loaded, profile);
        ActionsConfig actions = new ActionsConfig();
        actions.fromData(DataToString.mapFromString(Files.readString(folder.resolve("config.json"))).getMap("actions"));
        Animator animator = new Animator();
        animator.setup(instance, actions, false);
        for (String role : new Animator().getActions())
        {
            if (!actions.actions.containsKey(role)) throw new AssertionError("Unconfigured player action: " + role);
        }
        ControllerPosePass configured = new ControllerPosePass(profile);
        if (!configured.usesDefaults("idle", animator.idle)) throw new AssertionError("The installed preset is treated as a form override");
        animator.idle.config.speed = 2F;
        if (configured.usesDefaults("idle", animator.idle)) throw new AssertionError("Explicit action overrides are ignored");
        animator.playAnimation("bow");
        if (animator.actions.size() != 1 || animator.actions.get(0).isLooping() || animator.actions.get(0).config.bones.isEmpty())
        {
            throw new AssertionError("Mod action triggers did not retain the configured animation and bone mask");
        }
        String[] scenarios = {"idle", "walk", "sprint", "crouch", "jump", "fall", "swim", "crawl", "elytra", "creative", "ride", "sleep", "dead", "riptide", "sword", "bow", "crossbow", "shield", "eat", "drink", "trident", "spyglass", "horn", "brush", "transitions", "item_transitions"};
        Map<String, Object> results = new LinkedHashMap<>();
        long tickNanos = 0L;
        long renderNanos = 0L;
        int measuredTicks = 0;
        int poseSamples = 0;
        for (String scenario : scenarios)
        {
            Inputs inputs = new Inputs(scenario);
            ControllerPosePass pass = new ControllerPosePass(profile);
            pass.runtime.context.queries(inputs::query);
            int maxLayers = 0;
            double legMotion = 0D;
            double minimumScale = Double.POSITIVE_INFINITY;
            for (int tick = 0; tick < 60; tick++)
            {
                if (scenario.equals("transitions")) inputs.scenario = new String[] {"idle", "walk", "sprint", "jump", "fall", "walk"}[tick / 10];
                if (scenario.equals("item_transitions")) inputs.scenario = new String[] {"bow", "crossbow", "shield", "sword", "eat", "drink"}[tick / 10];
                inputs.tick = tick;
                pass.runtime.context.set("v.attack_time", inputs.scenario.equals("sword") ? tick % 6 / 6D : 0D);
                pass.runtime.context.set("v.is_holding_right", inputs.item().isEmpty() ? 0D : 1D);
                long beforeTick = System.nanoTime();
                pass.runtime.tick();
                if (tick >= 20)
                {
                    tickNanos += System.nanoTime() - beforeTick;
                    measuredTicks++;
                }
                maxLayers = Math.max(maxLayers, pass.runtime.samples(0F).size());
                for (float partial : new float[] {0F, 0.5F, 0.9F})
                {
                    loaded.model.resetPose();
                    long beforeRender = System.nanoTime();
                    pass.apply(null, instance, partial);
                    if (tick >= 20) renderNanos += System.nanoTime() - beforeRender;
                    finite(loaded, scenario);
                    legMotion = Math.max(legMotion, Math.abs(loaded.model.getGroup("left_leg").current.rotate.x));
                    for (String name : new String[] {"body", "head", "left_arm", "right_arm", "left_leg", "right_leg"})
                    {
                        Vector3f scale = loaded.model.getGroup(name).current.scale;
                        minimumScale = Math.min(minimumScale, Math.min(Math.abs(scale.x), Math.min(Math.abs(scale.y), Math.abs(scale.z))));
                    }
                    poseSamples++;
                }
            }
            if (maxLayers == 0 && !scenario.equals("dead")) throw new AssertionError("No active layers for " + scenario);
            if (scenario.equals("walk") && legMotion > 60D) throw new AssertionError("Walking was amplified by the inactive backwards layer: " + legMotion);
            if (minimumScale < 0.0001D && !scenario.equals("dead")) throw new AssertionError("Collapsed player bone: " + scenario + ", scale " + minimumScale);
            results.put(scenario, Map.of("max_layers", maxLayers, "max_left_leg_x", legMotion, "minimum_scale", minimumScale, "states", pass.runtime.states()));
            System.out.println("PASS " + scenario + ": " + maxLayers + " layers, leg motion " + legMotion);
        }
        checkHeadPitch(loaded, instance, profile);
        for (float yaw : new float[] {0F, 90F, 180F, -90F})
        {
            Inputs heading = new Inputs("walk");
            heading.yaw = yaw;
            ControllerPosePass pass = new ControllerPosePass(profile);
            pass.runtime.context.queries(heading::query);
            for (int tick = 0; tick < 100; tick++)
            {
                heading.tick = tick;
                pass.runtime.tick();
            }
            loaded.model.resetPose();
            pass.apply(null, instance, 0.5F);
            double rootYaw = loaded.model.getGroup("anchor_low").current.rotate.y;
            double headYaw = loaded.model.getGroup("head").current.rotate.y;
            double forward = ControllerContext.number(pass.runtime.context.get("v.sfdeke"));
            if (Math.abs(rootYaw) > 1D || Math.abs(headYaw) > 15D || forward < 0.99D)
            {
                throw new AssertionError("World heading " + yaw + " reversed the rig: root=" + rootYaw + ", head=" + headYaw + ", forward=" + forward);
            }
            System.out.println("PASS world heading " + yaw + ": root/head yaw " + rootYaw + "/" + headYaw);
        }
        ControllerPosePass sampling = new ControllerPosePass(profile);
        Inputs neutral = new Inputs("idle");
        sampling.runtime.context.queries(neutral::query);
        for (int tick = 0; tick < 5; tick++)
        {
            neutral.tick = tick;
            sampling.runtime.tick();
        }
        ControllerContext previous = profile.parser.bind(sampling.runtime.context);
        int clipSamples = 0;
        try
        {
            for (Animation animation : loaded.animations.getAll())
            {
                for (float phase : new float[] {0F, 0.25F, 0.75F, 1.25F})
                {
                    loaded.model.resetPose();
                    loaded.model.apply(null, animation, animation.getLengthInTicks() * phase, 1F, 0F, false);
                    finite(loaded, animation.id);
                    clipSamples++;
                }
            }
        }
        finally
        {
            profile.parser.bind(previous);
        }
        results.put("controller_definitions", profile.controllers.size());
        results.put("controller_states", profile.controllers.values().stream().mapToInt(definition -> definition.states().size()).sum());
        results.put("scenario_pose_samples", poseSamples);
        results.put("clip_pose_samples", clipSamples);
        results.put("mean_tick_ms", tickNanos / (measuredTicks * 1_000_000D));
        results.put("mean_render_ms", renderNanos / (measuredTicks * 3_000_000D));
        Files.writeString(Path.of("build/imported-controller-validation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results));
        System.out.println("PASS: " + poseSamples + " scenario poses and " + clipSamples + " clip samples; no rejected expressions");
        System.out.println("CPU mean tick/render ms: " + results.get("mean_tick_ms") + "/" + results.get("mean_render_ms"));
    }

    private static void finite(CubicLoader.LoadingInfo loaded, String scenario)
    {
        for (ModelGroup group : loaded.model.getAllGroups())
        {
            if (!group.current.translate.isFinite() || !group.current.rotate.isFinite() || !group.current.scale.isFinite())
            {
                throw new AssertionError("Non-finite pose: " + scenario + "/" + group.id);
            }
        }
    }

    private static void checkHeadPitch(CubicLoader.LoadingInfo loaded, Instance instance, ControllerProfile profile)
    {
        for (String scenario : List.of("idle", "walk", "sprint", "crouch"))
        {
            for (float pitch : new float[] {-60F, 0F, 60F})
            {
                Inputs input = new Inputs(scenario);
                input.pitch = pitch;
                ControllerPosePass pass = new ControllerPosePass(profile);
                pass.runtime.context.queries(input::query);
                double maximumError = 0D;
                for (int tick = 0; tick < 120; tick++)
                {
                    input.tick = tick;
                    pass.runtime.tick();
                    loaded.model.resetPose();
                    pass.apply(null, instance, 0.5F);
                    Vector3f angles = ControllerBoneTransforms.currentMatrix(loaded.model.getBone("head"))
                        .getUnnormalizedRotation(new Quaternionf()).getEulerAnglesZYX(new Vector3f());
                    if (tick > 20) maximumError = Math.max(maximumError, Math.abs(Math.toDegrees(angles.x) + pitch));
                }
                double limit = scenario.equals("crouch") ? 22D : 12D;
                if (maximumError > limit) throw new AssertionError("Head inherited the torso tilt: " + scenario + "/" + pitch + ": " + maximumError);
                System.out.println("PASS head pitch " + scenario + "/" + pitch + ": maximum offset " + maximumError);
            }
        }
    }

    private static final class Inputs
    {
        String scenario;
        int tick;
        float yaw;
        float pitch;

        Inputs(String scenario)
        {
            this.scenario = scenario;
        }

        String item()
        {
            return switch (this.scenario)
            {
                case "sword" -> "diamond_sword";
                case "bow", "crossbow", "shield", "trident", "spyglass", "brush" -> this.scenario;
                case "eat" -> "apple";
                case "drink" -> "potion";
                case "horn" -> "goat_horn";
                default -> "";
            };
        }

        Object query(String name, List<Object> args)
        {
            boolean moving = Set.of("walk", "sprint", "crouch", "swim", "crawl", "elytra", "creative").contains(this.scenario);
            double speed = this.scenario.equals("sprint") ? 0.28D : moving ? 0.12D : 0D;
            double vertical = this.scenario.equals("jump") ? 0.3D : this.scenario.equals("fall") ? -0.4D : 0D;
            double dx = -Math.sin(Math.toRadians(this.yaw)) * speed;
            double dz = Math.cos(Math.toRadians(this.yaw)) * speed;
            boolean using = !this.item().isEmpty() && !this.scenario.equals("sword");
            return switch (name)
            {
                case "is_on_ground" -> Set.of("jump", "fall", "swim", "elytra", "creative", "riptide").contains(this.scenario) ? 0D : 1D;
                case "is_alive" -> this.scenario.equals("dead") ? 0D : 1D;
                case "is_sneaking" -> this.scenario.equals("crouch") ? 1D : 0D;
                case "is_sprinting" -> this.scenario.equals("sprint") ? 1D : 0D;
                case "is_swimming", "is_in_water" -> this.scenario.equals("swim") ? 1D : 0D;
                case "is_crawling" -> this.scenario.equals("crawl") ? 1D : 0D;
                case "is_gliding" -> this.scenario.equals("elytra") ? 1D : 0D;
                case "is_creative_flying" -> this.scenario.equals("creative") ? 1D : 0D;
                case "is_using_riptide" -> this.scenario.equals("riptide") ? 1D : 0D;
                case "is_riding" -> this.scenario.equals("ride") ? 1D : 0D;
                case "is_sleeping" -> this.scenario.equals("sleep") ? 1D : 0D;
                case "is_jumping" -> this.scenario.equals("jump") ? 1D : 0D;
                case "is_local_player", "is_pack_setting_enabled" -> 1D;
                case "graphics_mode_is_any" -> args.contains("fancy") ? 1D : 0D;
                case "life_time" -> this.tick / 20D;
                case "time_stamp" -> (double) this.tick;
                case "delta_time" -> 0.05D;
                case "ground_speed", "ground_speed_mps" -> speed * 20D;
                case "modified_move_speed" -> speed * 20D / 4.316406D;
                case "vertical_speed" -> vertical * 20D;
                case "modified_distance_moved" -> speed * this.tick;
                case "position" -> args.isEmpty() || ControllerContext.number(args.get(0)) == 0D ? dx * this.tick
                    : ControllerContext.number(args.get(0)) == 1D ? vertical * this.tick : dz * this.tick;
                case "position_delta", "movement_direction" -> args.isEmpty() || ControllerContext.number(args.get(0)) == 0D ? dx
                    : ControllerContext.number(args.get(0)) == 1D ? vertical : dz;
                case "position_x" -> dx * this.tick;
                case "position_z" -> dz * this.tick;
                case "head_y_rotation", "body_y_rotation", "target_y_rotation" -> (double) this.yaw;
                case "target_x_rotation", "head_x_rotation", "head_pitch" -> (double) this.pitch;
                case "health", "max_health" -> this.scenario.equals("dead") && name.equals("health") ? 0D : 20D;
                case "main_hand_item_use_duration", "item_in_use_duration" -> using ? (this.tick + 1) / 20D : 0D;
                case "main_hand_item_max_duration" -> 36D;
                case "get_equipped_item_name" -> !args.isEmpty() && ControllerContext.number(args.get(0)) == 1D ? "" : this.item();
                case "is_item_name_any" -> args.subList(Math.min(1, args.size()), args.size()).contains(this.item().isEmpty() ? "" : "minecraft:" + this.item()) ? 1D : 0D;
                case "equipped_item_any_tag" -> args.stream().anyMatch(arg -> arg.toString().endsWith(":is_" + this.item()) || arg.toString().endsWith(":is_sword") && this.item().endsWith("sword")) && !this.item().isEmpty() ? 1D : 0D;
                case "blocking" -> this.scenario.equals("shield") ? 1D : 0D;
                case "equipment_count", "is_item_equipped" -> this.item().isEmpty() ? 0D : 1D;
                case "armor_texture_slot", "ticks_since_last_kinetic_weapon_hit" -> -1D;
                case "bone_origin", "bone_orientation_trs" -> Map.of();
                default -> 0D;
            };
        }
    }
}
