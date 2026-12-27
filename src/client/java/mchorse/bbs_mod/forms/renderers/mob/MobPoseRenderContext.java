package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;

/** Nested draw scopes restore the shared vanilla model even when rendering fails. */
public final class MobPoseRenderContext
{
    private static final ThreadLocal<Deque<MobPoseRenderContext>> CURRENT = ThreadLocal.withInitial(ArrayDeque::new);

    private IEntity animationTarget;
    private float transition;
    private MobSkeleton skeleton;
    private final Pose pose;
    private final Pose overlay;
    private final MatrixCache matrices;
    private final String prefix;
    private boolean picking;
    private final Map<ModelPart, Integer> pickingOffsets = new IdentityHashMap<>();
    private final Map<ModelPart, Transform> originals = new IdentityHashMap<>();
    private final Map<ModelPart, Boolean> visibility = new IdentityHashMap<>();
    private final Map<ModelPart, PoseTransform> transforms = new IdentityHashMap<>();
    private final Map<ModelPart, String> names = new IdentityHashMap<>();
    private final Map<ModelPart, MobSkeleton> layers = new IdentityHashMap<>();
    private final Map<MobSkeleton, Boolean> preparedLayers = new IdentityHashMap<>();
    private final Map<ModelPart, ModelPart> drivers = new IdentityHashMap<>();
    private final Map<ModelPart, Matrix4f> origins = new IdentityHashMap<>();
    /** What takes the bones of a draw that is only measured, or {@code null}. */
    private MobMeasure measure;
    /** The bone the layer that is drawn now placed itself at last, or {@code null}. */
    private String held;

    private MobPoseRenderContext(MobSkeleton skeleton, Pose pose, Pose overlay, MatrixCache matrices, String prefix, StencilMap pickingMap)
    {
        this.skeleton = skeleton;
        this.pose = pose;
        this.overlay = overlay;
        this.matrices = matrices;
        this.prefix = prefix;
        this.picking = pickingMap != null;

        if (pickingMap != null && pickingMap.increment && skeleton != null)
        {
            int offset = 1;

            for (ModelPart part : skeleton.getParts().values())
            {
                this.pickingOffsets.put(part, offset++);
            }
        }
    }

    public static void enter(MobSkeleton skeleton, Pose pose, Pose overlay)
    {
        enter(skeleton, pose, overlay, null, "");
    }

    public static void enter(MobSkeleton skeleton, Pose pose, Pose overlay, MatrixCache matrices, String prefix)
    {
        CURRENT.get().push(new MobPoseRenderContext(skeleton, pose, overlay, matrices, prefix, null));
    }

    public static void enterMeasuring(MobSkeleton skeleton, Pose pose, Pose overlay, MobMeasure measure)
    {
        enter(skeleton, pose, overlay);
        CURRENT.get().peek().measure = measure;
    }

    public static void enterPicking(MobSkeleton skeleton, Pose pose, Pose overlay, StencilMap pickingMap)
    {
        CURRENT.get().push(new MobPoseRenderContext(skeleton, pose, overlay, null, "", pickingMap));
    }

    /** Carries the bone offset in the picking shader's existing light attribute. */
    public static int pickingLight(ModelPart part, int light)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        return context == null || !context.picking ? light : context.pickingOffsets.getOrDefault(part, 0);
    }

    public static void animation(IEntity target, float transition)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context != null)
        {
            context.animationTarget = target;
            context.transition = transition;
        }
    }

    public static IEntity getAnimationTarget()
    {
        MobPoseRenderContext context = CURRENT.get().peek();
        return context == null ? null : context.animationTarget;
    }

    public static float getTransition()
    {
        MobPoseRenderContext context = CURRENT.get().peek();
        return context == null ? 0F : context.transition;
    }

    public static void exit()
    {
        Deque<MobPoseRenderContext> scopes = CURRENT.get();
        MobPoseRenderContext context = scopes.pop();

        for (Map.Entry<ModelPart, Transform> entry : context.originals.entrySet())
        {
            ModelPart part = entry.getKey();
            Transform original = entry.getValue();
            part.originX = original.translate.x;
            part.originY = original.translate.y;
            part.originZ = original.translate.z;
            part.pitch = original.rotate.x;
            part.yaw = original.rotate.y;
            part.roll = original.rotate.z;
            part.xScale = original.scale.x;
            part.yScale = original.scale.y;
            part.zScale = original.scale.z;
            part.visible = context.visibility.get(part);
        }

        if (scopes.isEmpty())
        {
            CURRENT.remove();
        }
    }

    public static void selectSkeleton(MobSkeleton selected)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context != null && context.skeleton != null)
        {
            if (context.skeleton.getModel() != selected.getModel())
            {
                /* Ageable renderers choose the adult or baby model when preparing their main render command. */
                Map<ModelPart, Integer> offsets = new IdentityHashMap<>();

                for (Map.Entry<String, ModelPart> entry : selected.getParts().entrySet())
                {
                    ModelPart original = context.skeleton.getParts().get(entry.getKey());
                    offsets.put(entry.getValue(), context.pickingOffsets.getOrDefault(original, 0));
                }

                context.pickingOffsets.clear();
                context.pickingOffsets.putAll(offsets);
                context.skeleton = selected;
            }
        }
    }

    public static void apply(MobSkeleton selected)
    {
        selectSkeleton(selected);
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context != null && context.skeleton != null)
        {
            context.applyPose();
        }
    }

    public static boolean isActive()
    {
        return !CURRENT.get().isEmpty();
    }

    public static boolean beginQueuedModel(MobSkeleton skeleton)
    {
        MobPoseRenderContext parent = CURRENT.get().peek();

        if (parent == null)
        {
            return false;
        }

        MobPoseRenderContext child = new MobPoseRenderContext(skeleton, parent.pose, parent.overlay,
            parent.skeleton != null && parent.skeleton.getModel() == skeleton.getModel() ? parent.matrices : null,
            parent.prefix, null);
        child.animationTarget = parent.animationTarget;
        child.transition = parent.transition;
        child.picking = parent.picking;

        for (Map.Entry<String, ModelPart> entry : skeleton.getParts().entrySet())
        {
            ModelPart base = parent.skeleton == null ? null : parent.skeleton.getParts().get(entry.getKey());
            child.pickingOffsets.put(entry.getValue(), parent.pickingOffsets.getOrDefault(base, 0));
        }

        CURRENT.get().push(child);
        return true;
    }

    public static boolean isCollecting()
    {
        for (MobPoseRenderContext context : CURRENT.get())
        {
            if (context.matrices != null)
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isPicking()
    {
        MobPoseRenderContext context = CURRENT.get().peek();
        return context != null && context.picking;
    }

    /**
     * @return the bone of the mob the part draws: its own name, or for a part of a layer (wool, armor...) the bone of the mob with the
     *         same name; {@code null} for a part that is no bone, and outside a draw of a mob
     */
    public static String boneOf(ModelPart part)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null)
        {
            return null;
        }

        String name = context.names.get(part);

        if (name != null)
        {
            return name;
        }

        MobSkeleton layer = context.layers.get(part);

        return layer == null ? null : layer.nameOf(part);
    }

    /**
     * @param part a part that is drawn, or {@code null} for what is not one (an item)
     * @return the bone of the mob it goes with: its own; the one of the same name for a layer; for what a layer puts on a bone, that bone; and for the rest
     *         (the wings of an elytra) the body. An empty text for a mob without bones
     */
    static String limbOf(ModelPart part)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null || context.skeleton == null)
        {
            return PieceReach.FORM;
        }

        Map<String, ModelPart> bones = context.skeleton.getParts();
        String name = part == null ? null : boneOf(part);

        if (name == null && context.held != null)
        {
            return context.held;
        }

        return name != null && bones.containsKey(name) ? name : bones.containsKey("body") ? "body" : PieceReach.FORM;
    }

    private void applyPose()
    {
        if (!this.originals.isEmpty())
        {
            /* A second render of the same draw (an effect pass, the depth pass, the glint) animates the model again, and the pose has to be put on it
             * again: from the values the parts had before it, so nothing is added twice */
            this.restoreParts();
        }

        this.applySkeleton(this.skeleton, true);
    }

    /** Puts the parts of the mob back as they were before the pose and forgets what was kept of them. */
    private void restoreParts()
    {
        for (Map.Entry<ModelPart, Transform> entry : this.originals.entrySet())
        {
            ModelPart part = entry.getKey();
            Boolean visible = this.visibility.get(part);

            restore(part, entry.getValue());

            if (visible != null)
            {
                part.visible = visible;
            }
        }

        this.originals.clear();
        this.visibility.clear();
        this.transforms.clear();
        this.names.clear();
        this.drivers.clear();
        this.origins.clear();
    }

    private void applySkeleton(MobSkeleton skeleton, boolean primary)
    {
        Pose combined = this.pose.copy();

        for (Map.Entry<String, PoseTransform> entry : this.overlay.transforms.entrySet())
        {
            PoseTransform target = combined.get(entry.getKey());
            PoseTransform value = entry.getValue();

            if (value.fix != 0F)
            {
                target.lerp(value, value.fix);
            }
            else
            {
                target.translate.add(value.translate);
                /* The scale of an overlay adds what is above or below 1, as the model forms do */
                target.scale.add(value.scale).sub(1F, 1F, 1F);
                target.addRotation(value);
                target.pivot.add(value.pivot);
                target.visible &= value.visible;
            }
        }

        for (Map.Entry<String, ModelPart> entry : skeleton.getParts().entrySet())
        {
            ModelPart part = entry.getValue();
            Transform original = new Transform();
            original.translate.set(part.originX, part.originY, part.originZ);
            original.rotate.set(part.pitch, part.yaw, part.roll);
            original.scale.set(part.xScale, part.yScale, part.zScale);
            this.originals.put(part, original);
            this.visibility.put(part, part.visible);
            if (primary)
            {
                this.names.put(part, entry.getKey());
            }

            ModelPart driver = skeleton.getDriver(entry.getKey());

            if (driver != null)
            {
                this.drivers.put(part, driver);
            }
            PoseTransform transform = combined.transforms.get(entry.getKey());

            if (transform == null)
            {
                continue;
            }

            this.transforms.put(part, transform);
            ModelTransform rest = part.getDefaultTransform();
            float weight = 1F - transform.fix;
            Vector3f rotation = poseRotation(transform);
            part.originX = rest.x() + (part.originX - rest.x()) * weight + transform.translate.x;
            part.originY = rest.y() + (part.originY - rest.y()) * weight + transform.translate.y;
            part.originZ = rest.z() + (part.originZ - rest.z()) * weight + transform.translate.z;
            /* The model of a mob has its Y axis down and the entity renderer turns it half a turn around Z: X and Y of the pose change their sign there */
            part.pitch = rest.pitch() + (part.pitch - rest.pitch()) * weight - rotation.x;
            part.yaw = rest.yaw() + (part.yaw - rest.yaw()) * weight - rotation.y;
            part.roll = rest.roll() + (part.roll - rest.roll()) * weight + rotation.z;
            part.xScale *= transform.scale.x;
            part.yScale *= transform.scale.y;
            part.zScale *= transform.scale.z;
            part.visible &= transform.visible;
        }
    }

    /**
     * The angles the pose adds to a part. The Euler angles of the pose are used as they are: taking them back from the quaternion gives
     * the other set of angles of the same rotation once Y passes a quarter turn, and the angles of a part are added to the ones the
     * model already has, so that set would turn the limb over.
     */
    private static Vector3f poseRotation(PoseTransform transform)
    {
        boolean secondary = transform.rotate2.x != 0F || transform.rotate2.y != 0F || transform.rotate2.z != 0F;

        if (transform.rotationMode == Transform.RotationMode.EULER && !secondary)
        {
            return new Vector3f(transform.rotate);
        }

        return Matrices.toCompatibleEulerZYXRadians(transform.createRotation(), transform.rotate, new Vector3f());
    }

    public static void beginFeatures(Iterable<MobSkeleton> models)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null || context.skeleton == null)
        {
            return;
        }

        context.held = null;

        for (MobSkeleton model : models)
        {
            for (Map.Entry<String, ModelPart> entry : model.getParts().entrySet())
            {
                ModelPart part = entry.getValue();

                if (!context.names.containsKey(part))
                {
                    context.layers.put(part, model);
                    ModelPart base = context.skeleton.getParts().get(entry.getKey());
                    context.pickingOffsets.put(part, context.pickingOffsets.getOrDefault(base, 0));
                }
            }
        }
    }

    public static void endFeatures()
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null)
        {
            return;
        }

        for (ModelPart part : context.layers.keySet())
        {
            Transform original = context.originals.remove(part);

            if (original != null)
            {
                restore(part, original);
                part.visible = context.visibility.remove(part);
            }

            context.transforms.remove(part);
            context.drivers.remove(part);
            context.pickingOffsets.remove(part);
        }

        context.layers.clear();
        context.preparedLayers.clear();
    }

    private static void restore(ModelPart part, Transform original)
    {
        part.originX = original.translate.x;
        part.originY = original.translate.y;
        part.originZ = original.translate.z;
        part.pitch = original.rotate.x;
        part.yaw = original.rotate.y;
        part.roll = original.rotate.z;
        part.xScale = original.scale.x;
        part.yScale = original.scale.y;
        part.zScale = original.scale.z;
    }

    /** Feature models must copy the native pose before adding the user's pose once. */
    public static void copiedTransform(ModelPart target, ModelPart source)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context != null && context.layers.containsKey(target))
        {
            Transform original = context.originals.get(source);

            if (original != null)
            {
                restore(target, original);
                target.visible = context.visibility.get(source);

                if (context.names.containsKey(source))
                {
                    /* Armor reuses the same model for several equipment slots. */
                    context.preparedLayers.remove(context.layers.get(target));
                }
            }
        }
    }

    /** Prepare before ModelPart's visibility test, including hidden feature bones. */
    public static void prepare(ModelPart part)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        /* Collecting the matrices of the bones draws nothing: a bone the mob hides (the saddle and the bridle of a camel that has none) is shown for it
         * so it still gets its matrix, and goes back to what it was when the scope ends */
        if (context != null && context.matrices != null && context.names.containsKey(part))
        {
            part.visible = true;
        }

        if (context != null && context.layers.containsKey(part))
        {
            MobSkeleton model = context.layers.get(part);

            if (context.preparedLayers.putIfAbsent(model, true) == null)
            {
                context.applySkeleton(model, false);
            }
        }
    }

    public static void beforeRotate(ModelPart part, MatrixStack stack)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null || !context.originals.containsKey(part))
        {
            return;
        }

        ModelPart driver = context.drivers.get(part);

        if (driver != null && context.transforms.containsKey(driver))
        {
            MatrixStackUtils.multiply(stack, MobPoseMatrices.difference(driver, context.originals.get(driver), context.transforms.get(driver)));
        }

        PoseTransform transform = context.transforms.get(part);
        Vector3f pivot = transform == null ? new Vector3f() : transform.pivot;
        context.origins.put(part, new Matrix4f(stack.peek().getPositionMatrix())
            .translate((part.originX + pivot.x) / 16F, (part.originY + pivot.y) / 16F, (part.originZ + pivot.z) / 16F));
        stack.translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F);
    }

    public static void afterRotate(ModelPart part, MatrixStack stack)
    {
        MobPoseRenderContext context = CURRENT.get().peek();

        if (context == null || !context.originals.containsKey(part))
        {
            return;
        }

        PoseTransform transform = context.transforms.get(part);
        Vector3f pivot = transform == null ? new Vector3f() : transform.pivot;

        if (context.names.containsKey(part))
        {
            context.held = context.names.get(part);

            if (context.measure != null)
            {
                context.measure.bone(context.held, new Matrix4f(stack.peek().getPositionMatrix()), context.origins.get(part));
            }
        }

        if (context.matrices != null && context.names.containsKey(part))
        {
            context.matrices.put(StringUtils.combinePaths(context.prefix, context.names.get(part)),
                new Matrix4f(stack.peek().getPositionMatrix()), context.origins.get(part), new Vector3f(-part.pitch, -part.yaw, part.roll));
        }

        stack.translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
    }
}
