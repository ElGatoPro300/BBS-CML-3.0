package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.effects.color.ColorEffectsKeyframeFactory;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

public class KeyframeFactories
{
    public static final Map<String, IKeyframeFactory> FACTORIES = new HashMap<>();

    public static final ColorKeyframeFactory COLOR = new ColorKeyframeFactory();
    public static final ColorEffectsKeyframeFactory COLOR_EFFECTS = new ColorEffectsKeyframeFactory();
    public static final TransformKeyframeFactory TRANSFORM = new TransformKeyframeFactory();
    /** One of a transform too, for what works with those. */
    public static final PathPointKeyframeFactory PATH_POINT = new PathPointKeyframeFactory();
    public static final PoseTransformKeyframeFactory POSE_TRANSFORM = new PoseTransformKeyframeFactory();
    public static final PoseKeyframeFactory POSE = new PoseKeyframeFactory();
    public static final BooleanKeyframeFactory BOOLEAN = new BooleanKeyframeFactory();
    public static final StringKeyframeFactory STRING = new StringKeyframeFactory();
    public static final ItemSnapshotKeyframeFactory ITEM_SNAPSHOT = new ItemSnapshotKeyframeFactory();
    public static final BlockSnapshotKeyframeFactory BLOCK_SNAPSHOT = new BlockSnapshotKeyframeFactory();
    public static final ParticleSnapshotKeyframeFactory PARTICLE_SNAPSHOT = new ParticleSnapshotKeyframeFactory();
    public static final PovChatHistoryKeyframeFactory POV_CHAT_HISTORY = new PovChatHistoryKeyframeFactory();
    public static final PovChatSuggestionsKeyframeFactory POV_CHAT_SUGGESTIONS = new PovChatSuggestionsKeyframeFactory();
    public static final PovTextKeyframeFactory POV_TEXT = new PovTextKeyframeFactory();
    public static final FloatKeyframeFactory FLOAT = new FloatKeyframeFactory();
    public static final DoubleKeyframeFactory DOUBLE = new DoubleKeyframeFactory();
    public static final BoneConstraintKeyframeFactory BONE_CONSTRAINT = new BoneConstraintKeyframeFactory();
    public static final BoneConstraintsKeyframeFactory BONE_CONSTRAINTS = new BoneConstraintsKeyframeFactory();
    public static final IntegerKeyframeFactory INTEGER = new IntegerKeyframeFactory();
    public static final LongKeyframeFactory LONG = new LongKeyframeFactory();
    public static final LinkKeyframeFactory LINK = new LinkKeyframeFactory();
    public static final Vector3fKeyframeFactory VECTOR3F = new Vector3fKeyframeFactory(new Vector3f());
    public static final Vector3fKeyframeFactory VECTOR3F_SCALE = new Vector3fKeyframeFactory(new Vector3f(1F, 1F, 1F));
    public static final Vector4fKeyframeFactory VECTOR4F = new Vector4fKeyframeFactory();
    public static final CursorCropKeyframeFactory CURSOR_CROP = new CursorCropKeyframeFactory();
    public static final AnchorKeyframeFactory ANCHOR = new AnchorKeyframeFactory();
    public static final ActorLinkKeyframeFactory ACTOR_LINK = new ActorLinkKeyframeFactory();
    public static final MountLinkKeyframeFactory MOUNT_LINK = new MountLinkKeyframeFactory();
    public static final BlockStateKeyframeFactory BLOCK_STATE = new BlockStateKeyframeFactory();
    public static final ItemStackKeyframeFactory ITEM_STACK = new ItemStackKeyframeFactory();
    public static final NbtTrackValueKeyframeFactory NBT_VALUE = new NbtTrackValueKeyframeFactory();
    public static final ActionsConfigKeyframeFactory ACTIONS_CONFIG = new ActionsConfigKeyframeFactory();
    public static final ActionsOverlayKeyframeFactory ACTIONS_OVERLAY = new ActionsOverlayKeyframeFactory();
    public static final FormulaKeyframeFactory FORMULA = new FormulaKeyframeFactory();
    public static final IKKeyframeFactory IK =new IKKeyframeFactory();
    public static final IKReachKeyframeFactory IK_REACH = new IKReachKeyframeFactory();
    public static final PhysicsKeyframeFactory PHYSICS = new PhysicsKeyframeFactory();
    public static final WindKeyframeFactory WIND = new WindKeyframeFactory();
    public static final FramebufferResolutionKeyframeFactory FRAMEBUFFER_RESOLUTION = new FramebufferResolutionKeyframeFactory();
    public static final FramebufferViewExtentKeyframeFactory FRAMEBUFFER_VIEW_EXTENT = new FramebufferViewExtentKeyframeFactory();
    public static final ShapeKeysKeyframeFactory SHAPE_KEYS = new ShapeKeysKeyframeFactory();
    public static final ParticleSettingsKeyframeFactory PARTICLE_SETTINGS = new ParticleSettingsKeyframeFactory();

    public static boolean isNumeric(IKeyframeFactory factory)
    {
        return factory instanceof DoubleKeyframeFactory
            || factory instanceof FloatKeyframeFactory
            || factory instanceof IntegerKeyframeFactory
            || factory instanceof LongKeyframeFactory
            || factory instanceof Vector3fKeyframeFactory;
    }

    /**
     * Prefer {@link BaseKeyframeFactoryValue#getFactory()} when present; this
     * bridge is the MVP fallback for Values without a typed factory attachment
     * (runtime-type map). Long-term: first-class factory on every overlayable Value.
     */
    public static IOverlayChannelProvider resolveOverlayProvider(BaseValueBasic property)
    {
        if (property instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            IOverlayChannelProvider provider = IOverlayChannelProvider.of(factoryValue.getFactory());

            if (provider != null && provider.supportsKeyframeOverlay())
            {
                return provider;
            }
        }

        Object runtime = property == null ? null : property.getOriginalValue();

        return resolveOverlayProvider(runtime);
    }

    /**
     * Runtime-type fallback when the Value has no attached factory.
     */
    public static IOverlayChannelProvider resolveOverlayProvider(Object runtime)
    {
        if (runtime instanceof Float)
        {
            return FLOAT;
        }

        if (runtime instanceof Double)
        {
            return DOUBLE;
        }

        if (runtime instanceof Integer)
        {
            return INTEGER;
        }

        if (runtime instanceof Long)
        {
            return LONG;
        }

        if (runtime instanceof Boolean)
        {
            return BOOLEAN;
        }

        if (runtime instanceof ShapeKeys)
        {
            return SHAPE_KEYS;
        }

        if (runtime instanceof Pose)
        {
            return POSE;
        }

        return null;
    }

    /** Whether the keyframes of a track can go to another one: the ones of a point of a path are also transforms. */
    public static boolean holdsSame(IKeyframeFactory<?> a, IKeyframeFactory<?> b)
    {
        return a == b || a instanceof TransformKeyframeFactory && b instanceof TransformKeyframeFactory;
    }

    public static void setup()
    {
        FACTORIES.put("color", COLOR);
        /* Only reads the old tracks, which ColorMigration moves to the colour modifiers when a film or a state loads */
        FACTORIES.put("color_effects", COLOR_EFFECTS);
        FACTORIES.put("transform", TRANSFORM);
        FACTORIES.put("path_point", PATH_POINT);
        FACTORIES.put("pose_transform", POSE_TRANSFORM);
        FACTORIES.put("pose", POSE);
        FACTORIES.put("ik", IK);
        FACTORIES.put("ik_reach", IK_REACH);
        FACTORIES.put("physics", PHYSICS);
        FACTORIES.put("bone_constraint", BONE_CONSTRAINT);
        FACTORIES.put("bone_constraints", BONE_CONSTRAINTS);
        FACTORIES.put("wind", WIND);
        FACTORIES.put("framebuffer_resolution", FRAMEBUFFER_RESOLUTION);
        FACTORIES.put("framebuffer_view_extent", FRAMEBUFFER_VIEW_EXTENT);
        FACTORIES.put("boolean", BOOLEAN);
        FACTORIES.put("string", STRING);
        FACTORIES.put("item_snapshot", ITEM_SNAPSHOT);
        FACTORIES.put("block_snapshot", BLOCK_SNAPSHOT);
        FACTORIES.put("particle_snapshot", PARTICLE_SNAPSHOT);
        FACTORIES.put("pov_chat_history", POV_CHAT_HISTORY);
        FACTORIES.put("pov_chat_suggestions", POV_CHAT_SUGGESTIONS);
        FACTORIES.put("pov_text", POV_TEXT);
        FACTORIES.put("float", FLOAT);
        FACTORIES.put("double", DOUBLE);
        FACTORIES.put("integer", INTEGER);
        FACTORIES.put("long", LONG);
        FACTORIES.put("link", LINK);
        FACTORIES.put("vector3f", VECTOR3F);
        FACTORIES.put("vector3f_scale", VECTOR3F_SCALE);
        FACTORIES.put("vector4f", VECTOR4F);
        FACTORIES.put("cursor_crop", CURSOR_CROP);
        FACTORIES.put("anchor", ANCHOR);
        FACTORIES.put("actor_link", ACTOR_LINK);
        FACTORIES.put("mount_link", MOUNT_LINK);
        FACTORIES.put("block_state", BLOCK_STATE);
        FACTORIES.put("item_stack", ITEM_STACK);
        FACTORIES.put("nbt_value", NBT_VALUE);
        FACTORIES.put("actions_config", ACTIONS_CONFIG);
        FACTORIES.put("actions_overlay", ACTIONS_OVERLAY);
        FACTORIES.put("formula", FORMULA);
        FACTORIES.put("shape_keys", SHAPE_KEYS);
        FACTORIES.put("particle_settings", PARTICLE_SETTINGS);

        KeyframeOverlayContract.assertConsistent(FLOAT, 0F);
        KeyframeOverlayContract.assertConsistent(DOUBLE, 0D);
        KeyframeOverlayContract.assertConsistent(INTEGER, 0);
        KeyframeOverlayContract.assertConsistent(LONG, 0L);
        KeyframeOverlayContract.assertConsistent(BOOLEAN, false);
        KeyframeOverlayContract.assertConsistent(SHAPE_KEYS, new ShapeKeys());
        KeyframeOverlayContract.assertConsistent(POSE, null);
    }
}
