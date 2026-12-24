package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.modifiers.effects.ICopyDrawEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class FormRenderingContext
{
    public FormRenderType type;
    public IEntity entity;
    public MatrixStack stack;
    public int light;
    public int overlay;
    public float transition;
    public float animationTick = Float.NaN;
    public float previewTick = Float.NaN;
    public final Camera camera = new Camera();
    public StencilMap stencilMap;
    public boolean ui;
    public int color;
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
    /** Trail copies in the Limb scope: the bones of a mob form that the copy shows; {@code null} for all of them or for any other form. */
    public Set<String> limbBones;
    /** Trail copies without propagation: the root form is drawn without its body parts. */
    public boolean skipBodyParts;
    /** What the geometry modifiers of the form a body part hangs from do about it, while it is drawn. */
    public GeometryAbove geometryAbove = GeometryAbove.NONE;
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
    public MatrixStack world = new MatrixStack();

    public FormRenderingContext()
    {}

    public FormRenderingContext set(FormRenderType type, IEntity entity, MatrixStack stack, int light, int overlay, float transition)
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
        this.color = 0xffffffff;
        this.modelRenderer = false;
        this.renderEquipment = true;
        this.matchWorldLookAt = false;
        this.cameraRelative = false;
        this.bakedPoses = null;
        this.mobStates = null;
        this.skipBodyParts = false;
        this.limbBones = null;
        this.stepGroups = null;
        this.limbDeltas = null;
        this.drawEffects = null;
        this.bodyPartNesting = 0;
        this.maskPass = false;
        this.geometryAbove = GeometryAbove.NONE;
        this.undeformed = null;
        this.world = new MatrixStack();

        if (entity != null && (this.type == FormRenderType.ENTITY || this.type == FormRenderType.MODEL_BLOCK))
        {
            double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
            double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition);
            double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);
            float bodyYaw = Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition);

            this.world.translate(x, y, z);
            this.world.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));
        }

        return this;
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
        copy.modelRenderer = this.modelRenderer;
        copy.cameraRelative = this.cameraRelative;
        copy.renderEquipment = this.renderEquipment;
        copy.matchWorldLookAt = this.matchWorldLookAt;
        copy.bakedPoses = this.bakedPoses;
        copy.mobStates = this.mobStates;
        copy.stepGroups = this.stepGroups;
        copy.limbBones = this.limbBones;
        copy.skipBodyParts = this.skipBodyParts;
        copy.limbDeltas = this.limbDeltas;
        copy.drawEffects = this.drawEffects;
        copy.bodyPartNesting = this.bodyPartNesting;
        copy.geometryAbove = this.geometryAbove;
        copy.undeformed = this.undeformed;
        copy.maskPass = true;

        return copy;
    }

    private static MatrixStack copyOf(MatrixStack stack)
    {
        MatrixStack copy = new MatrixStack();

        copy.peek().getPositionMatrix().set(stack.peek().getPositionMatrix());
        copy.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        return copy;
    }

    /**
     * Shapes what is drawn next with a geometry modifier.
     *
     * @param matrix what it does, in the space the stack is in; {@code null} for nothing
     * @return what {@link #undeform} has to be given when the stack is popped
     */
    public Matrix4f deform(Matrix4f matrix)
    {
        Matrix4f before = this.undeformed;

        if (matrix != null)
        {
            Matrix4f at = this.stack.peek().getPositionMatrix();
            Matrix4f back = new Matrix4f(at).mul(new Matrix4f(matrix).invert()).mul(new Matrix4f(at).invert());

            if (back.isFinite())
            {
                this.undeformed = before == null ? back : new Matrix4f(before).mul(back);
            }

            MatrixStackUtils.deform(this.stack, matrix);
        }

        return before;
    }

    /**
     * Takes out of the stack what the geometry modifiers of the forms above do, for a form that always faces the camera: it has no side to be stretched along, and it would only change its
     * size. {@link #undeform} has to be given what there was ({@link #getUndeformed}) when the stack is popped.
     */
    public void pose()
    {
        this.stack.peek().getPositionMatrix().set(this.posedMatrix());
        this.undeformed = null;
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
        Matrix4f at = this.stack.peek().getPositionMatrix();

        return this.undeformed == null ? new Matrix4f(at) : new Matrix4f(this.undeformed).mul(at);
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

    public FormRenderingContext camera(net.minecraft.client.render.Camera camera)
    {
        this.camera.position.set(camera.getPos().x, camera.getPos().y, camera.getPos().z);
        this.camera.rotation.set(MathUtils.toRad(-camera.getPitch()), MathUtils.toRad(camera.getYaw()), 0F);
        this.camera.fov = MathUtils.toRad(MinecraftClient.getInstance().options.getFov().getValue());
        this.camera.view.identity().rotate(camera.getRotation());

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
