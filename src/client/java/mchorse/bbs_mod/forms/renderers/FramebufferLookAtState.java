package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.utils.FramebufferLookAt;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a framebuffer form remembers of its last draw so the matrices of the gizmos (which have no render context) can follow the billboard and
 * the camera content: the camera, where the form is and how it is turned, and the matrices of the quad before and after it faced the camera.
 * The maths is in {@link FramebufferLookAt}; this only samples the inputs.
 */
public final class FramebufferLookAtState
{
    /** The camera of the form editor for the frame being drawn, so the gizmos can resolve the look-at before a world draw has sampled it. */
    private static final ThreadLocal<Camera> PREVIEW_CAMERA = new ThreadLocal<>();

    private final Camera camera = new Camera();
    private final Vector3f target = new Vector3f();
    private final Matrix4f world = new Matrix4f();
    private final Matrix4f capturedPre = new Matrix4f();
    private final Matrix4f capturedPost = new Matrix4f();

    private boolean billboard;
    private boolean content;
    private boolean sampleValid;
    private boolean worldValid;

    /** The draw already applies the view of the camera (the orbit of the form editor), so a billboard must not bake it again. */
    private boolean viewSpaceAlready;
    private boolean hasBillboardCapture;

    public static void bindPreviewCamera(Camera camera)
    {
        PREVIEW_CAMERA.set(camera);
    }

    public static void unbindPreviewCamera()
    {
        PREVIEW_CAMERA.remove();
    }

    /** The look-at applies in the world, a film and the preview of the editor; it does not in the thumbnails, which have no camera to orbit. */
    public static boolean isLookAtPass(FormRenderingContext context)
    {
        return context != null && !context.ui && context.camera != null;
    }

    public boolean billboard()
    {
        return this.billboard;
    }

    public boolean content()
    {
        return this.content;
    }

    public boolean hasBillboardCapture()
    {
        return this.hasBillboardCapture;
    }

    public boolean viewSpaceAlready()
    {
        return this.viewSpaceAlready || (PREVIEW_CAMERA.get() != null && !this.sampleValid);
    }

    /**
     * Samples the inputs of this draw. A pass with both options off clears the sample, so the matrices do not keep a look-at the user has turned
     * off; a thumbnail leaves it as it was.
     *
     * @param formMatrix the matrix of the form as the draw received it, before the buffer resets it. In the world it is relative to the camera
     *                   and has no view in it, so the form is at the camera plus its translation and is turned as its rotation says (what is
     *                   drawn, whatever the entity or the model block does to place it). The entity of those draws is a stub at the origin, so
     *                   neither its position nor the stack {@code world} can be used there
     */
    public void capture(FormRenderingContext context, boolean wantsBillboard, boolean wantsContent, Matrix4f formMatrix)
    {
        boolean pass = isLookAtPass(context);

        this.billboard = wantsBillboard && pass;
        this.content = wantsContent && pass;

        if (!pass)
        {
            return;
        }

        if (!this.billboard && !this.content)
        {
            this.sampleValid = false;
            this.worldValid = false;
            this.viewSpaceAlready = false;

            return;
        }

        this.camera.copy(context.camera);
        this.target.set(this.formPosition(context));
        this.sampleValid = true;
        this.viewSpaceAlready = context.modelRenderer;

        /* Gizmos aligned with the world draw take the look-at from the camera of the game, not from the orbit of the editor */
        if (context.matchWorldLookAt)
        {
            MinecraftClient client = MinecraftClient.getInstance();

            if (client != null && client.gameRenderer != null)
            {
                FormRenderingContext sample = new FormRenderingContext();

                sample.camera(client.gameRenderer.getCamera());
                this.camera.copy(sample.camera);
            }
        }

        /* The world draw: where the form really is and how it is turned */
        if (!context.modelRenderer && formMatrix != null)
        {
            Vector3f translation = formMatrix.getTranslation(new Vector3f());

            this.target.set(
                (float) (this.camera.position.x + translation.x),
                (float) (this.camera.position.y + translation.y),
                (float) (this.camera.position.z + translation.z));
            this.world.set(MatrixStackUtils.stripScale(formMatrix));
            this.worldValid = true;
        }
        /* Orientation only: the scale of the form must not enter the buffer, or the content would zoom and look like the view extent shrinking */
        else if (context.world != null)
        {
            this.world.set(MatrixStackUtils.stripScale(context.world.peek().getPositionMatrix()));
            this.worldValid = true;
        }
        else
        {
            this.world.identity();
            this.worldValid = false;
        }
    }

    /** Remembers the matrix of the quad before it faced the camera (only in the view space of the editor, where the gizmos need it). */
    public void capturePre(Matrix4f matrix)
    {
        this.hasBillboardCapture = false;

        if (this.viewSpaceAlready)
        {
            this.capturedPre.set(matrix);
        }
    }

    /** Turns the quad of a draw to face the camera and remembers the result for the gizmos. */
    public void faceCamera(MatrixStack stack)
    {
        MatrixStack.Entry entry = stack.peek();

        FramebufferLookAt.faceCamera(entry.getPositionMatrix(), entry.getNormalMatrix(), this.camera.view, this.viewSpaceAlready);

        if (this.viewSpaceAlready)
        {
            this.capturedPost.set(entry.getPositionMatrix());
            this.hasBillboardCapture = true;
        }
    }

    /** Turns the content of the buffer to look at the form from the camera. */
    public void orientContent(MatrixStack stack)
    {
        Matrix4f content = FramebufferLookAt.contentOrientation(this.eye(), this.target, this.camera.rotation.y, this.worldValid ? this.world : null);

        if (content == null)
        {
            return;
        }

        Matrix3f normal = new Matrix3f();

        stack.peek().getPositionMatrix().mul(content);
        content.normal(normal);
        stack.peek().getNormalMatrix().set(normal);
    }

    /** Excludes the form's physical rotation so it still affects world lighting. */
    public Matrix3f contentViewRotation()
    {
        if (!this.content || !this.sampleValid)
        {
            return null;
        }

        Matrix4f view = FramebufferLookAt.contentOrientation(this.eye(), this.target, this.camera.rotation.y, null);

        return view == null ? null : new Matrix3f(view);
    }

    /**
     * For the matrices of the gizmos: the form matrix as the highlight blit draws it. In the editor the gizmo is drawn with the view applied, so
     * the parent is chosen as {@code form * inverse(pre) * post}, which makes the gizmo land on the quad that was drawn.
     */
    public void applyBillboardToGizmo(MatrixStack stack)
    {
        boolean viewSpace = this.viewSpaceAlready();

        if (viewSpace && this.hasBillboardCapture)
        {
            Matrix4f form = new Matrix4f(stack.peek().getPositionMatrix());
            Matrix4f inverse = new Matrix4f(this.capturedPre);

            if (Math.abs(inverse.determinant()) > 1.0E-8F)
            {
                inverse.invert();
                stack.peek().getPositionMatrix().set(form).mul(inverse).mul(this.capturedPost);
            }
        }
        else if (!viewSpace)
        {
            /* In the world or a film the matrix has no view yet */
            FramebufferLookAt.faceCamera(stack.peek().getPositionMatrix(), stack.peek().getNormalMatrix(), this.camera.view, false);
        }
    }

    /** Keeps the sample of the last draw, and only when nothing has been drawn yet falls back to the preview camera or the one of the game. */
    public boolean ensureSample(IEntity entity, float transition)
    {
        if (this.sampleValid)
        {
            return true;
        }

        Camera preview = PREVIEW_CAMERA.get();

        if (preview != null)
        {
            this.camera.copy(preview);
            this.viewSpaceAlready = true;

            return this.targetFromEntity(entity, transition);
        }

        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.gameRenderer == null)
        {
            return false;
        }

        FormRenderingContext sample = new FormRenderingContext();

        sample.camera(client.gameRenderer.getCamera());
        this.camera.copy(sample.camera);
        this.viewSpaceAlready = false;

        return this.targetFromEntity(entity, transition);
    }

    private boolean targetFromEntity(IEntity entity, float transition)
    {
        if (entity != null)
        {
            this.target.set(
                (float) Lerps.lerp(entity.getPrevX(), entity.getX(), transition),
                (float) Lerps.lerp(entity.getPrevY(), entity.getY(), transition),
                (float) Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition));

            this.world.identity();
            this.world.translate(this.target.x, this.target.y, this.target.z);
            this.world.rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition)));
            this.worldValid = true;
        }
        else
        {
            this.target.set((float) this.camera.position.x, (float) this.camera.position.y, (float) this.camera.position.z);
            this.world.identity();
            this.worldValid = false;
        }

        return true;
    }

    private Vector3f formPosition(FormRenderingContext context)
    {
        if (context.world != null)
        {
            return context.world.peek().getPositionMatrix().getTranslation(new Vector3f());
        }

        if (context.entity != null)
        {
            float transition = context.getTransition();

            return new Vector3f(
                (float) Lerps.lerp(context.entity.getPrevX(), context.entity.getX(), transition),
                (float) Lerps.lerp(context.entity.getPrevY(), context.entity.getY(), transition),
                (float) Lerps.lerp(context.entity.getPrevZ(), context.entity.getZ(), transition));
        }

        return new Vector3f((float) context.camera.position.x, (float) context.camera.position.y, (float) context.camera.position.z);
    }

    private Vector3f eye()
    {
        return new Vector3f((float) this.camera.position.x, (float) this.camera.position.y, (float) this.camera.position.z);
    }
}
