package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.DeformedVaos;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineImmediateLayers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedMesh;
import mchorse.bbs_mod.forms.renderers.utils.VaoPass;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.lang.ref.Cleaner;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Draws the tube or the band of a path. Render thread only. */
final class PathShapeRenderer
{
    private static final Cleaner CLEANER = Cleaner.create();
    /** A path with no image has its color alone. */
    private static final Link PLAIN = Link.assets("textures/pixel.png");

    private final PathForm form;
    private final Uploaded uploaded = new Uploaded();

    /** What the mesh has on the GPU, which has to be freed when the form is not used any more. */
    private static final class Uploaded
    {
        private PathMesh mesh;
        private ModelVAO vao;
        private PathMesh outlined;
        private OutlineRecordedHulls.Handle outline;

        private ModelVAO getVao(PathMesh mesh)
        {
            if (this.mesh == mesh)
            {
                return this.vao;
            }

            float[] tangents = BBSRendering.calculateTangents(mesh.getPositions(), mesh.getNormals(), mesh.getTexCoords());
            ModelVAOData data = new ModelVAOData(mesh.getPositions(), mesh.getNormals(), tangents, mesh.getTexCoords());

            if (this.vao == null)
            {
                this.vao = new ModelVAO(data);
            }
            else
            {
                this.vao.upload(data);
            }

            this.vao.keepFormUvSource(data).setData(data);
            this.mesh = mesh;

            return this.vao;
        }

        /** The hull that the Outline (Geometry) draws around it. */
        private OutlineRecordedHulls.Handle getOutline(PathMesh mesh, IntSupplier image)
        {
            if (this.outlined != mesh)
            {
                OutlineRecordedMesh surface = new OutlineRecordedMesh();

                for (int i = 0; i < mesh.getTriangles(); i++)
                {
                    surface.triangle(getCorners(mesh, i * 3));
                }

                /* Its image can have holes */
                surface.seeThrough(true);
                this.deleteOutline();
                this.outline = OutlineRecordedHulls.own(surface, image);
                this.outlined = mesh;
            }

            return this.outline;
        }

        private void deleteOutline()
        {
            if (this.outline != null)
            {
                this.outline.delete();
                this.outline = null;
            }
        }

        private void delete()
        {
            this.deleteOutline();

            if (this.vao != null)
            {
                this.vao.delete();
                this.vao = null;
            }
        }

        /** Of any thread. */
        private void release()
        {
            MinecraftClient.getInstance().execute(this::delete);
        }
    }

    private static float[] getCorners(PathMesh mesh, int first)
    {
        float[] corners = new float[OutlineRecordedMesh.CORNER * 3];

        for (int i = 0; i < 3; i++)
        {
            System.arraycopy(mesh.getPositions(), (first + i) * 3, corners, i * OutlineRecordedMesh.CORNER, 3);
            System.arraycopy(mesh.getNormals(), (first + i) * 3, corners, i * OutlineRecordedMesh.CORNER + 3, 3);
            System.arraycopy(mesh.getTexCoords(), (first + i) * 2, corners, i * OutlineRecordedMesh.CORNER + 6, 2);
        }

        return corners;
    }

    static ColorBounds getBounds(PathMesh mesh)
    {
        Vector3f min = mesh.getMin();
        Vector3f max = mesh.getMax();

        return new ColorBounds(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    PathShapeRenderer(PathForm form)
    {
        this.form = form;

        CLEANER.register(this, this.uploaded::release);
    }

    Link getTexture()
    {
        Link texture = this.form.texture.get();

        return texture == null ? PLAIN : texture;
    }

    private int getTextureId()
    {
        return BBSModClient.getTextures().getTexture(this.getTexture()).id;
    }

    void render(FormRenderingContext context, PathMesh mesh, Supplier<ShaderProgram> shader)
    {
        boolean picking = context.isPicking();
        MatrixStack stack = SoftFlatDraw.copyOf(context.stack);

        if (picking && OutlineBodyMask.drawing() && this.hasOutline())
        {
            OutlineRecordedHulls.drawIntoMask(this.uploaded.getOutline(mesh, this::getTextureId), stack);
        }

        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        BoneDeform deform = stream == null ? null : stream.within(stack.peek().getPositionMatrix());
        VaoPass pass = new VaoPass(() -> DeformedVaos.of(this.uploaded.getVao(mesh), PieceReach.FORM, deform, null), stack, context.overlay, 1F, 1F);
        Color tint = new Color().set(context.color, true);

        tint.mul(this.form.color.get());

        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        ColorBounds bounds = getBounds(mesh);
        ColorPassPlan plan = VanillaFormColorPass.layerEffectsOf(formPlan, bounds);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        float formOpacity = tint.a;
        int light = context.light;
        boolean ui = context.ui;

        tint.a = formPlan.alphaOfForm(tint.a);
        BBSModClient.getTextures().bindTexture(this.getTexture());

        if (!picking)
        {
            this.capture(mesh, pass, tint.a);
        }

        Vector3f middle = new Vector3f(mesh.getMin()).add(mesh.getMax()).mul(0.5F);
        DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(stack, middle.x, middle.y, middle.z);
        /* With No shading it is drawn after the shader pack composed the frame, with the programs of the mod */
        Runnable after = () -> VanillaFormColorPass.forcingNativePrograms(() -> this.draw(pass, mesh, () -> pass.effects(plan, bounds, BBSShaders::getModel, tint, light), bounds, tint.a, formOpacity, light, false));

        if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), ui, picking, true, true, distance, after))
        {
            return;
        }

        Runnable body = () ->
        {
            if (!SoftFlatDraw.hiddenBody(tint.a, ui, picking))
            {
                pass.effects(plan, bounds, shader, tint, light);
                pass.glint(glint, tint.a, this.getTextureId(), light);
            }
        };

        if (!SoftFlatDraw.tryDefer(tint.a, ui, picking, true, distance, () -> this.draw(pass, mesh, body, bounds, tint.a, formOpacity, light, false)))
        {
            this.draw(pass, mesh, picking ? () -> pass.effects(plan, bounds, shader, tint, light) : body, bounds, tint.a, formOpacity, light, !picking);
        }
    }

    private boolean hasOutline()
    {
        return !OutlineImmediateLayers.layersOf(this.form, false).isEmpty();
    }

    /** What the Outline (Visual) goes around. */
    private void capture(PathMesh mesh, VaoPass pass, float opacity)
    {
        int texture = this.getTextureId();

        ModelOutlineRenderer.get().captureBody(() ->
        {
            int bound = ShaderDrawScope.getShaderTexture(0);

            ShaderDrawScope.setShaderTexture(0, texture);
            ModelVAORenderer.render(BBSShaders.getOutlineMask(), pass.mesh().get(), pass.stack(), 1F, 1F, 1F, opacity, 0, OutlineImmediateLayers.OVERLAY);
            ShaderDrawScope.setShaderTexture(0, bound);
        });

        if (this.hasOutline())
        {
            OutlineRecordedHulls.capture(this.form, this.uploaded.getOutline(mesh, this::getTextureId), pass.stack(), false);
        }
    }

    /** @param live whether it is drawn now and not from a queue */
    private void draw(VaoPass pass, PathMesh mesh, Runnable body, ColorBounds bounds, float opacity, float formOpacity, int light, boolean live)
    {
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* The two faces of a band are almost in the same place; one that is mirrored shows its inside */
        if (pass.stack().peek().getPositionMatrix().determinant() > 0F)
        {
            GlStateManager._enableCull();
        }
        else
        {
            GlStateManager._disableCull();
        }

        try
        {
            body.run();
        }
        finally
        {
            if (culling)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }
        }

        if (this.hasOutline())
        {
            OutlineRecordedHulls.draw(this.form, this.uploaded.getOutline(mesh, this::getTextureId), bounds, pass.stack(), opacity, formOpacity, light, live, false);
        }
    }
}
