package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.modifiers.effects.ICopyDrawEffect;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesAbove;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.platform.Cameras;
import mchorse.bbs_mod.platform.PoseStacks;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.Minecraft;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.List;
import java.util.Map;

public class FormRenderingContext
{
    public FormRenderType type;
    public IEntity entity;
    public PoseStack stack;
    public int light;
    public int overlay;
    public float transition;
    public float animationTick = Float.NaN;
    public float previewTick = Float.NaN;
    public final Camera camera = new Camera();
    public StencilMap stencilMap;
    public boolean ui;
    /** Children are being flattened into a framebuffer, rather than drawn into the inventory target. */
    public boolean framebufferContent;
    public int color;
    /** The one for what hangs from the form that is drawn, when it is drawn before it: the opacity a copy gives to a form is only its own. */
    public int partsColor;
    public boolean modelRenderer;
    /** Whether the armor, the held items and the other pieces worn by a model are drawn: an editor preview can leave them out. */
    public boolean renderEquipment = true;
    /**
     * F7 / world-preview gizmos: orbit stack still has {@code camera.view}, but look-at
     * content (Framebuffer camera-content, etc.) must match the live world ENTITY draw.
     */
    public boolean matchWorldLookAt;
    /** The replay is drawn relative to the camera: its stack is not in the space of the world. */
    public boolean cameraRelative;
    /**
     * Trail copies: baked bone poses to draw instead of solving (animation, IK, physics)
     * again, by form; {@code null} for an ordinary draw.
     */
    public Map<Form, BakedPose> bakedPoses;
    /** Trail copies: the animation state of each mob form at the time of the copy (walk cycle, swing, head); {@code null} for an ordinary draw. */
    public Map<Form, MobAnimationState> mobStates;
    /** A mob whose Step holds some bones at another time: those bones and the values they are animated from; {@code null} for none. */
    public List<MobStepGroup> stepGroups;
    /** Trail copies in the Limb scope: what the copy shows of each form; {@code null} for everything. */
    public CopyReach reach;
    /** Trail copies of a body part: that body part, which takes the transform of the copy, and the state of the copy; {@code null} when they are of the whole actor. */
    public Form copied;
    public InstanceDrawState copiedState;
    /** Trail copies without propagation: the root form is drawn without its body parts. */
    public boolean skipBodyParts;
    /** What the geometry modifiers of the form a body part hangs from do about it, while it is drawn. */
    public GeometryAbove geometryAbove = GeometryAbove.NONE;
    /** What the lines of the form a body part hangs from have to do with it, while it is drawn. */
    public MotionLinesAbove motionLinesAbove = MotionLinesAbove.NONE;
    /** From the space of the stack to what the root of the tree that is drawn hangs from, for the constraints of its body parts and bones; {@code null} when there are none. */
    public Matrix4f hanging;
    /** Goes in front of a matrix of the stack to take out of it what those modifiers did to the forms above; {@code null} when they did nothing. */
    private Matrix4f undeformed;
    /** The draw is the silhouette of a group of forms (see OutlineGroupShells): a mob collects its cuboids and draws their faces flat, whatever its picking draw does with the program of a shader pack. */
    public boolean maskPass;
    /** Trail copies: per-bone transform changes to apply to the final pose, by model form. */
    public Map<Form, CopyLimbDeltas> limbDeltas;
    /** Trail copies: extra draw steps modifiers asked for (a renderer that knows them runs them); {@code null} for none. */
    public List<ICopyDrawEffect> drawEffects;

    /**
     * Depth while a form is drawn as another form's body part. A framebuffer form uses it to switch to a lit quad over a flat buffer, so the
     * diffuse light follows the bone that carries it (the pitch of a head, say).
     */
    public int bodyPartNesting;

    /**
     * The form in the world, with no camera: the position and the body yaw of its entity (for an entity or a model block), then the transform of
     * every form on the way down. A framebuffer form reads it to know where it is and how it is turned (the stack of the draw is relative to the
     * camera and may carry its view).
     */
    public PoseStack world = new PoseStack();

    public FormRenderingContext()
    {}

    public FormRenderingContext set(FormRenderType type, IEntity entity, PoseStack stack, int light, int overlay, float transition)
    {
        this.type = type == null ? FormRenderType.ENTITY : type;
        this.entity = entity;
        this.stack = stack;
        this.light = light;
        this.overlay = overlay;
        this.transition = transition;
        this.animationTick = Float.NaN;
        this.previewTick = Float.NaN;
        this.stencilMap = null;
        this.ui = entity != null && entity.isRenderingInUI();
        this.framebufferContent = false;
        this.color = 0xffffffff;
        this.modelRenderer = false;
        this.renderEquipment = true;
        this.matchWorldLookAt = false;
        this.cameraRelative = false;
        this.bakedPoses = null;
        this.mobStates = null;
        this.skipBodyParts = false;
        this.reach = null;
        this.copied = null;
        this.copiedState = null;
        this.stepGroups = null;
        this.limbDeltas = null;
        this.drawEffects = null;
        this.bodyPartNesting = 0;
        this.maskPass = false;
        this.geometryAbove = GeometryAbove.NONE;
        this.motionLinesAbove = MotionLinesAbove.NONE;
        this.undeformed = null;
        this.hanging = null;
        this.world = new PoseStack();

        if (entity != null && (this.type == FormRenderType.ENTITY || this.type == FormRenderType.MODEL_BLOCK))
        {
            double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
            double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition);
            double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);
            float bodyYaw = Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition);

            this.world.translate(x, y, z);
            this.world.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        }

        return this;
    }

    private static void unwind(PoseStack stack, PoseStack.Pose at)
    {
        while (stack.last() != at && !PoseStacks.isBase(stack))
        {
            stack.popPose();
        }
    }

    /** @return what puts the draw back where it is now, for when what is drawn next fails in the middle: the game stops when something is left in its stack */
    public Runnable keep()
    {
        PoseStack stack = this.stack;
        PoseStack world = this.world;
        PoseStack.Pose at = stack.last();
        PoseStack.Pose worldAt = world.last();
        Matrix4f undeformed = this.undeformed;
        int light = this.light;

        return () ->
        {
            this.stack = stack;
            this.world = world;
            this.undeformed = undeformed;
            this.light = light;

            unwind(stack, at);
            unwind(world, worldAt);
        };
    }

    /** @return what a copy shows of a form that is being drawn, or {@code null} for all of it */
    public CopyReach.Shown shown(Form form)
    {
        return this.reach == null ? null : this.reach.of(form);
    }

    /** A copy of the context with stacks of its own, to draw the same form again with another purpose (the silhouette of a group). */
    public FormRenderingContext maskCopy()
    {
        FormRenderingContext copy = new FormRenderingContext();

        copy.type = this.type;
        copy.entity = this.entity;
        copy.stack = copyOf(this.stack);
        copy.world = copyOf(this.world);
        copy.light = this.light;
        copy.overlay = this.overlay;
        copy.transition = this.transition;
        copy.animationTick = this.animationTick;
        copy.previewTick = this.previewTick;
        copy.camera.copy(this.camera);
        copy.ui = this.ui;
        copy.color = this.color;
        copy.partsColor = this.partsColor;
        copy.modelRenderer = this.modelRenderer;
        copy.cameraRelative = this.cameraRelative;
        copy.renderEquipment = this.renderEquipment;
        copy.matchWorldLookAt = this.matchWorldLookAt;
        copy.bakedPoses = this.bakedPoses;
        copy.mobStates = this.mobStates;
        copy.stepGroups = this.stepGroups;
        copy.reach = this.reach;
        copy.copied = this.copied;
        copy.copiedState = this.copiedState;
        copy.skipBodyParts = this.skipBodyParts;
        copy.limbDeltas = this.limbDeltas;
        copy.drawEffects = this.drawEffects;
        copy.bodyPartNesting = this.bodyPartNesting;
        copy.geometryAbove = this.geometryAbove;
        copy.motionLinesAbove = this.motionLinesAbove;
        copy.undeformed = this.undeformed;
        copy.hanging = this.hanging;
        copy.maskPass = true;

        return copy;
    }

    private static PoseStack copyOf(PoseStack stack)
    {
        PoseStack copy = new PoseStack();

        copy.last().pose().set(stack.last().pose());
        copy.last().normal().set(stack.last().normal());

        return copy;
    }

    /**
     * Shapes what is drawn next with a geometry modifier. What has no way back (it is flattened to nothing) stays as it is.
     *
     * @param matrix what it does, in the space the stack is in; {@code null} for nothing
     * @return what {@link #undeform} has to be given when the stack is popped, or {@link #straighten} when it is not
     */
    public Matrix4f deform(Matrix4f matrix)
    {
        Matrix4f before = this.undeformed;

        if (matrix != null)
        {
            Matrix4f at = this.stack.last().pose();
            Matrix4f back = new Matrix4f(at).mul(new Matrix4f(matrix).invert()).mul(new Matrix4f(at).invert());

            if (back.isFinite())
            {
                this.undeformed = before == null ? back : new Matrix4f(before).mul(back);
                MatrixStackUtils.deform(this.stack, matrix);
            }
        }

        return before;
    }

    /**
     * Takes out of the stack what the last {@link #deform} did, wherever the stack is now: some forms leave it turned for their body parts.
     *
     * @param before what {@link #deform} gave
     */
    public void straighten(Matrix4f before)
    {
        PoseStack.Pose at = this.stack.last();
        Matrix4f back = this.undeformed;

        if (back != null && back != before)
        {
            back = before == null ? back : new Matrix4f(before).invert().mul(back);
            at.pose().mulLocal(back);
            at.normal().mulLocal(back.normal(new Matrix3f()));
        }

        this.undeformed = before;
    }

    /**
     * Takes out of the stack what the geometry modifiers do, for a form that has to be placed without them. {@link #undeform} has to be given what there was ({@link #getUndeformed}) when
     * the stack is popped.
     *
     * @return what they do, for {@link MatrixStackUtils#stretch} once it is placed, or {@code null} for nothing
     */
    public Matrix4f pose()
    {
        Matrix4f stretch = this.undeformed == null ? null : new Matrix4f(this.undeformed).invert();

        this.stack.last().pose().set(this.posedMatrix());
        this.undeformed = null;

        return stretch;
    }

    /** Turns the form to the camera. The geometry modifiers act on it as it is seen then: turned after them, it would only get bigger. */
    public void faceCamera()
    {
        Matrix4f undeformed = this.undeformed;
        Matrix4f stretch = this.pose();

        MatrixStackUtils.billboard(this.stack);
        MatrixStackUtils.stretch(this.stack, stretch);
        this.undeformed = undeformed;
    }

    /** @return from the form turned to the camera to the form as it is placed, for one that is about to be drawn */
    public Matrix4f facing()
    {
        Matrix4f placed = this.posedMatrix();
        PoseStack stack = new PoseStack();

        stack.last().pose().set(placed);
        MatrixStackUtils.billboard(stack);

        return placed.invert().mul(stack.last().pose());
    }

    public Matrix4f getUndeformed()
    {
        return this.undeformed;
    }

    public void undeform(Matrix4f before)
    {
        this.undeformed = before;
    }

    /** Where the stack is without what the geometry modifiers of the forms above do: for what follows a place and not a face (the physics, the ropes). */
    public Matrix4f posedMatrix()
    {
        Matrix4f at = this.stack.last().pose();

        return this.undeformed == null ? new Matrix4f(at) : new Matrix4f(this.undeformed).mul(at);
    }

    /** Where the stack is from what the root of the tree hangs from, or {@code null} when nothing asks for it. */
    public Matrix4f place()
    {
        return this.hanging == null ? null : new Matrix4f(this.hanging).mul(this.posedMatrix());
    }

    /** @return whether the form is drawn as the body part of another form */
    public boolean isBodyPart()
    {
        return this.bodyPartNesting > 0;
    }

    public FormRenderingContext stepGroups(List<MobStepGroup> groups)
    {
        this.stepGroups = groups == null || groups.isEmpty() ? null : groups;

        return this;
    }

    public FormRenderingContext animationTick(float tick)
    {
        this.animationTick = tick;

        return this;
    }

    public FormRenderingContext previewTick(float tick)
    {
        this.previewTick = tick;

        return this;
    }

    public FormRenderingContext camera(Camera camera)
    {
        this.camera.copy(camera);
        this.camera.updateView();

        return this;
    }

    public FormRenderingContext camera(net.minecraft.client.Camera camera)
    {
        this.camera.position.set(Cameras.position(camera).x, Cameras.position(camera).y, Cameras.position(camera).z);
        this.camera.rotation.set(MathUtils.toRad(-Cameras.pitch(camera)), MathUtils.toRad(Cameras.yaw(camera)), 0F);
        this.camera.fov = MathUtils.toRad(Minecraft.getInstance().options.fov().get());
        this.camera.view.identity().rotate(camera.rotation());

        return this;
    }

    public FormRenderingContext stencilMap(StencilMap stencilMap)
    {
        this.stencilMap = stencilMap;

        return this;
    }

    public FormRenderingContext inUI()
    {
        this.ui = true;

        return this;
    }

    public FormRenderingContext color(int color)
    {
        this.color = color;

        return this;
    }

    public FormRenderingContext equipment(boolean renderEquipment)
    {
        this.renderEquipment = renderEquipment;

        return this;
    }

    public FormRenderingContext modelRenderer()
    {
        this.modelRenderer = true;

        return this;
    }

    public FormRenderingContext matchWorldLookAt()
    {
        this.matchWorldLookAt = true;

        return this;
    }

    public float getTransition()
    {
        return this.transition;
    }

    public boolean isPicking()
    {
        return this.stencilMap != null;
    }

    public int getPickingIndex()
    {
        return this.stencilMap == null ? -1 : this.stencilMap.objectIndex;
    }
}
