package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.utils.CurvedPlaneGeometry;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.utils.TexturedQuadPass;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

public class BillboardFormRenderer<T extends BillboardForm> extends FormRenderer<T>
{
    public BillboardFormRenderer(T form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        PoseStack stack = new PoseStack();

        stack.pushPose();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 1.5F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        VertexFormat format = DefaultVertexFormat.ENTITY;

        this.renderModel(format, BBSShaders::getModel,
            stack,
            OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, Colors.WHITE,
            context.getTransition(), true, false
        );

        stack.popPose();
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        boolean shading = this.form.shading.get();

        if (BBSRendering.isIrisWorldShadersEnabled())
        {
            shading = true;
        }

        VertexFormat format = shading || !context.isPicking() ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        Supplier<GlProgram> shader = this.getShader(context,
            shading ? BBSShaders.vanilla(BBSShaders.modelPipeline) : BBSShaders.vanilla(BbsRenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE),
            shading ? BBSShaders::getPickerBillboardProgram : BBSShaders::getPickerBillboardNoShadingProgram
        );

        /* An image drawn into the buffer of a framebuffer form under a pack: with the program of the model, flat (the pack lights the quad that shows the buffer; the vanilla program would apply the lightmap
         * and the diffuse a second time) and writing the attachments of its PBR when it has any (see FramebufferEmission) */
        if (context.stencilMap == null && !context.ui && FramebufferEmission.inFill() && BBSRendering.isFramebufferContentUnlit())
        {
            format = DefaultVertexFormat.ENTITY;
            shader = BBSShaders::getModel;
        }

        /* A framebuffer's unlit fill must not inherit diffuse lighting from the native entity program. */
        else if ((context.captureAlbedo || BBSRendering.isFramebufferContentUnlit()) && !context.isPicking())
        {
            shader = BBSShaders::getModelCapture;
        }

        int light = context.isPicking() ? context.getPickingIndex() : context.light;
        boolean inventory = context.type == FormRenderType.ITEM_INVENTORY && !context.framebufferContent;
        boolean openGl = GlState.isOpenGl();
        boolean culling = openGl ? GL11.glIsEnabled(GL11.GL_CULL_FACE) : GlState.isCullEnabled();
        int cullFace = openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;

        try
        {
            if (inventory)
            {
                /* Iris can leave culling disabled: the opposite normal of the coincident back face would darken the icon. */
                if (openGl)
                {
                    GL11.glCullFace(GL11.GL_BACK);
                }
                GlState._enableCull();
            }

            this.renderModel(format, shader, context.stack, context.overlay, light, context.color, context.getTransition(), context.ui || inventory, context.isPicking());
        }
        finally
        {
            if (openGl)
            {
                GL11.glCullFace(cullFace);
            }

            if (culling)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }
        }
    }

    /** Whether the image never changes, so the field of its silhouette for the outline is kept (a video overrides it: its frames change). */
    protected boolean isStill()
    {
        return true;
    }

    protected Texture getTexture(float transition)
    {
        Link link = this.form.texture.get();

        return link == null ? null : BBSModClient.getTextures().getTexture(link);
    }

    private void renderModel(VertexFormat format, Supplier<GlProgram> shader, PoseStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
    {
        Texture texture = this.getTexture(transition);

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            return;
        }

        float w = texture.width;
        float h = texture.height;
        float ow = w;
        float oh = h;

        /* TL = top left, BR = bottom right */
        Vector4f crop = this.form.crop.get();
        float uvTLx = crop.x / w;
        float uvTLy = crop.y / h;
        float uvBRx = 1F - crop.z / w;
        float uvBRy = 1F - crop.w / h;

        Quad uvQuad = new Quad();

        uvQuad.p1.set(uvTLx, uvTLy, 0F);
        uvQuad.p2.set(uvBRx, uvTLy, 0F);
        uvQuad.p3.set(uvTLx, uvBRy, 0F);
        uvQuad.p4.set(uvBRx, uvBRy, 0F);

        float uvFinalTLx = uvTLx;
        float uvFinalTLy = uvTLy;
        float uvFinalBRx = uvBRx;
        float uvFinalBRy = uvBRy;

        if (this.form.resizeCrop.get())
        {
            uvFinalTLx = 0F;
            uvFinalTLy = 0F;
            uvFinalBRx = 1F;
            uvFinalBRy = 1F;

            w = w - crop.x - crop.z;
            h = h - crop.y - crop.w;
        }

        /* Calculate quad's size (vertices, not UV) */
        float ratioX = w > h ? h / w : 1F;
        float ratioY = h > w ? w / h : 1F;
        float TLx = (uvFinalTLx - 0.5F) * ratioY;
        float TLy = -(uvFinalTLy - 0.5F) * ratioX;
        float BRx = (uvFinalBRx - 0.5F) * ratioY;
        float BRy = -(uvFinalBRy - 0.5F) * ratioX;

        float offsetX = this.form.offsetX.get();
        float offsetY = this.form.offsetY.get();
        float rotation = this.form.rotation.get();

        if (offsetX != 0F || offsetY != 0F || rotation != 0F)
        {
            float centerX = (crop.x + (ow - crop.z)) / 2F / ow;
            float centerY = (crop.y + (oh - crop.w)) / 2F / oh;
            Matrix4f matrix = new Matrix4f()
                .translate(centerX, centerY, 0F)
                .rotateZ(MathUtils.toRad(rotation))
                .translate(offsetX / ow, offsetY / oh, 0F)
                .translate(-centerX, -centerY, 0F);

            uvQuad.transform(matrix);
        }

        Color color = this.form.color.get().copy();

        color.mul(overlayColor);

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(matrices);
        }

        float[] quadXY = {TLx, TLy, BRx, TLy, TLx, BRy, BRx, BRy};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};

        if (FramebufferEmission.filling() && this.form.texture.get() != null)
        {
            FramebufferEmission.note(this.form.texture.get(), texture);
        }

        CurvedPlaneGeometry.CurveConfig curve = new CurvedPlaneGeometry.CurveConfig(
            this.form.curve.get(), this.form.curveAxis.get(), this.form.curveSegments.get()
        );

        TexturedQuadPass.submit(new TexturedQuadPass.Spec(
            this.form, format, texture, shader, matrices, color, quadXY, uvXY, overlay, light,
            ui, picking, this.isStill(), false, this.form.linear.get(), this.form.mipmap.get(),
            1F, false, null, curve.isCurved() ? curve : null
        ));
    }
}
