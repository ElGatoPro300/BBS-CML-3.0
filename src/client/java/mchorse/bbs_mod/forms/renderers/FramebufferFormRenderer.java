package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.utils.FramebufferView;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatGlintSpace;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public class FramebufferFormRenderer extends FormRenderer<FramebufferForm>
{
    /* Pulls the sort key of a face toward the camera so a soft mesh nearly coplanar with it is drawn before it. */
    private static final double SOFT_FACE_NEAR_BIAS = 0.05D;

    private static final Quad quad = new Quad();
    private static final Quad uvQuad = new Quad();

    private IEntity entity = new StubEntity();

    /** What the last draw knew of the camera, for the billboard and the camera content (and for the matrices of the gizmos) */
    private final FramebufferLookAtState lookAt = new FramebufferLookAtState();

    public FramebufferFormRenderer(FramebufferForm form)
    {
        super(form);
    }

    /**
     * Maps a point from offscreen ortho space ({@code setOrtho(-1, 1, 1, -1, …)}) to the
     * textured quad's local XY used in {@link #renderModel} — must match gizmo origins.
     */
    private Matrix4f createFboToQuadLocalMatrix()
    {
        float unitX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get());
        float unitY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get());
        Matrix4f matrix = new Matrix4f();

        /* One unit of the buffer is one unit of the quad whatever the view extent: the extent only shows more of the canvas */
        matrix.identity();
        matrix.scale(unitX, unitY, 0F);

        return matrix;
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        boolean billboard = this.form.billboard.get();
        boolean cameraContent = this.form.cameraContent.get();
        boolean applyLookAt = (billboard || cameraContent) && this.lookAt.ensureSample(entity, transition);

        stack.push();
        this.applyTransforms(stack, false, transition);

        if (applyLookAt && billboard)
        {
            this.lookAt.applyBillboardToGizmo(stack);
        }

        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        Matrix4f fboToQuad = this.createFboToQuadLocalMatrix();
        Matrix4f composer = new Matrix4f(mm).mul(fboToQuad);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                MatrixCache childMatrices = new MatrixCache();
                MatrixStack fboStack = new MatrixStack();

                fboStack.push();

                /* The content is the form seen from the camera, so the parts sit in that frame */
                if (applyLookAt && cameraContent)
                {
                    this.lookAt.orientContent(fboStack);
                }

                MatrixStackUtils.applyTransform(fboStack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(entity, fboStack, childMatrices, "", transition);

                fboStack.pop();

                String partPrefix = StringUtils.combinePaths(prefix, String.valueOf(i));

                for (Map.Entry<String, MatrixCacheEntry> entry : childMatrices.entrySet())
                {
                    MatrixCacheEntry child = entry.getValue();
                    Matrix4f childM = child.matrix();

                    if (childM == null)
                    {
                        continue;
                    }

                    String childKey = entry.getKey();
                    String fullPath = childKey.isEmpty() ? partPrefix : StringUtils.combinePaths(partPrefix, childKey);
                    Matrix4f mappedM = new Matrix4f(composer).mul(childM);
                    Matrix4f childO = child.origin();
                    Matrix4f mappedO = childO != null ? new Matrix4f(composer).mul(childO) : mappedM;

                    if (child.evaluatedRotation() != null)
                    {
                        matrices.put(fullPath, mappedM, mappedO, child.evaluatedRotation());
                    }
                    else
                    {
                        matrices.put(fullPath, mappedM, mappedO);
                    }
                }
            }

            i += 1;
        }

        stack.pop();
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        if (this.form.parts.getAll().isEmpty())
        {
            int size = 32;

            context.batcher.icon(Icons.PLAYER, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
        }
        else
        {
            MatrixStack stack = context.batcher.getContext().getMatrices();
            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            stack.push();

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(180F));
            stack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            stack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            this.renderBodyParts(new FormRenderingContext()
                .set(FormRenderType.ENTITY, this.entity, stack, LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, context.getTransition())
                .inUI());

            stack.pop();
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
        Framebuffer framebuffer = pool.get(
            FramebufferView.edge(this.form.width.get(), this.form.viewExtentX.get()),
            FramebufferView.edge(this.form.height.get(), this.form.viewExtentY.get()));

        /* The forms inside are drawn into the framebuffer: the shells they leave for the end of their group are drawn there too, not after it */
        try (OutlineGroupShells.Scope shells = OutlineGroupShells.isolate())
        {
            this.renderFramebuffer(context, framebuffer);
        }
        finally
        {
            pool.release(framebuffer);
        }
    }

    private void renderFramebuffer(FormRenderingContext context, Framebuffer framebuffer)
    {
        int x;
        int y;
        int width;
        int height;

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer viewport = stack.mallocInt(4);

            GL30.glGetIntegerv(GL30.GL_VIEWPORT, viewport);

            x = viewport.get(0);
            y = viewport.get(1);
            width = viewport.get(2);
            height = viewport.get(3);
        }

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] scissorBox = new int[4];
        float[] clearColor = new float[4];

        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);

        Vector3f light0 = RenderSystem.shaderLightDirections[0];
        Vector3f light1 = RenderSystem.shaderLightDirections[1];
        Matrix4f projectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter vertexSorter = RenderSystem.getVertexSorting();
        boolean savedCullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        /* Before the fill resets the matrix: where the form is and how it is turned in the world */
        this.lookAt.capture(context, this.form.billboard.get(), this.form.cameraContent.get(), new Matrix4f(context.stack.peek().getPositionMatrix()));

        /* Which route lights the content: a vanilla world bakes the lighting into the buffer and the quad is shown unlit; under a shader pack,
         * as a body part of another form, or with No shading the buffer is flat albedo and the quad is lit once (or not at all). */
        boolean noshading = this.form.noshadingOpacity.get();
        boolean irisPack = BBSRendering.isIrisShadersEnabled();
        boolean asBodyPart = context.isBodyPart();
        boolean bakeWorldLighting = !irisPack && !noshading && !asBodyPart;

        try
        {
            this.renderFramebufferInner(context, framebuffer, x, y, width, height, prevDraw, prevRead, scissorEnabled, scissorBox, clearColor,
                light0, light1, projectionMatrix, vertexSorter, cullFace, noshading, irisPack, asBodyPart, bakeWorldLighting);
        }
        finally
        {
            /* The cull state as it was: the quad may turn it off, and the forms drawn after it would inherit that */
            if (savedCullEnabled)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }

            GL11.glCullFace(cullFace);
        }
    }

    private void renderFramebufferInner(FormRenderingContext context, Framebuffer framebuffer, int x, int y, int width, int height, int prevDraw, int prevRead,
        boolean scissorEnabled, int[] scissorBox, float[] clearColor, Vector3f light0, Vector3f light1, Matrix4f projectionMatrix, VertexSorter vertexSorter,
        int cullFace, boolean noshading, boolean irisPack, boolean asBodyPart, boolean bakeWorldLighting)
    {
        /* Front-face culling only while the content is drawn (the projection is flipped in Y); restored before the quad */
        GL30.glCullFace(GL30.GL_FRONT);

        if (bakeWorldLighting)
        {
            BBSRendering.setupMatchingWorldDiffuseLighting();
        }
        else
        {
            RenderSystem.setShaderLights(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
        }

        float halfX = FramebufferView.extent(this.form.viewExtentX.get());
        float halfY = FramebufferView.extent(this.form.viewExtentY.get());

        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-halfX, halfX, halfY, -halfY, -500F, 500F), VertexSorter.BY_Z);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();

        framebuffer.apply();
        RenderSystem.disableScissor();

        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        framebuffer.clear();

        context.stack.push();
        context.stack.peek().getPositionMatrix().identity();
        context.stack.peek().getNormalMatrix().identity();

        if (this.lookAt.content())
        {
            this.lookAt.orientContent(context.stack);
        }

        int light = context.light;

        /* The flat route lights nothing inside the buffer; the baked one keeps the light of the caller, so the content matches the world around */
        if (!bakeWorldLighting)
        {
            context.light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        }

        /* Blending as GL really holds it, not as the cache of the game believes: a shader pack sets per-buffer blend modes with calls the cache
         * never sees, and after one of its entity programs the alpha can be left at 0 while the colors paint, which shows as black texels */
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glEnable(GL11.GL_BLEND);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        try
        {
            Runnable fill = () -> ModelOutlineRenderer.get().renderTarget(() -> this.renderIsolatedBodyParts(context, bakeWorldLighting));

            if (bakeWorldLighting)
            {
                BBSRendering.renderOffscreen(fill);
            }
            else
            {
                BBSRendering.runFramebufferContentUnlit(() -> BBSRendering.renderOffscreen(fill));
            }
        }
        finally
        {
            RenderSystem.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            context.light = light;

            /* The fill leaves the lightmap off: the world and the quad need it back */
            BBSRendering.restoreWorldRenderState();
            BBSRendering.prepareVanillaEntityLighting();
        }

        context.stack.pop();

        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);

        RenderSystem.viewport(x, y, width, height);

        if (scissorEnabled)
        {
            RenderSystem.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        }
        else
        {
            RenderSystem.disableScissor();
        }

        RenderSystem.setShaderLights(light0, light1);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.setProjectionMatrix(projectionMatrix, vertexSorter);
        GL11.glCullFace(cullFace);

        /* A vanilla bake is shown unlit (it is lit already). Under a pack or as a body part the flat albedo gets the light of the world once;
         * in an inventory or a thumbnail, or with No shading, it is unlit as well (a pack darkens the preview slightly even at full light) */
        boolean shading = !noshading && !context.isPicking() && !context.ui && (irisPack || asBodyPart);
        VertexFormat format = shading ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_COLOR;
        Supplier<ShaderProgram> shader = shading ? GameRenderer::getRenderTypeEntityTranslucentProgram : GameRenderer::getPositionTexColorProgram;

        /* The host bones are turned half a turn before their body parts, so the front of the quad faces the other way for the vanilla light;
         * a pack rebuilds the normals from the view and reads it inverted, so it keeps the front */
        QuadLighting lighting = new QuadLighting(asBodyPart && !irisPack ? -1F : 1F, shading && asBodyPart && irisPack);

        this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, context.color, context.ui, context.isPicking(), lighting);
    }

    /**
     * Draws the body parts one by one, putting the lighting and the state of the world back around each: an offscreen draw leaves the lightmap
     * off, and under a pack or a loader the next part would sample a dead one and come out black.
     */
    private void renderIsolatedBodyParts(FormRenderingContext context, boolean bakeWorldLighting)
    {
        if (context.skipBodyParts || this.form.parts.getAllTyped().isEmpty())
        {
            return;
        }

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            this.prepareContentLighting(bakeWorldLighting);

            try
            {
                this.renderBodyPart(part, context);
            }
            finally
            {
                BBSRendering.restoreWorldRenderState();
            }
        }

        this.prepareContentLighting(bakeWorldLighting);
    }

    /** The lightmap and the overlay of the content; the baked route also takes the diffuse light of the world, the flat one a light on each side. */
    private void prepareContentLighting(boolean bakeWorldLighting)
    {
        BBSRendering.prepareVanillaEntityLighting();

        if (bakeWorldLighting)
        {
            BBSRendering.setupMatchingWorldDiffuseLighting();
        }
        else
        {
            RenderSystem.setShaderLights(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
        }
    }

    /** How the quad that shows the buffer is lit: the sign of its front normal, and whether it culls its faces (the lit quad of a body part under a pack). */
    private record QuadLighting(float frontNz, boolean cullFaces)
    {}

    private void renderModel(Texture texture, VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking, QuadLighting lighting)
    {
        float w = texture.width;
        float h = texture.height;

        /* TL = top left, BR = bottom right*/
        Vector4f crop = new Vector4f(0, 0, 0, 0);
        float uvTLx = crop.x / w;
        float uvTLy = crop.y / h;
        float uvBRx = 1 - crop.z / w;
        float uvBRy = 1 - crop.w / h;

        uvQuad.p1.set(uvTLx, uvTLy, 0);
        uvQuad.p2.set(uvBRx, uvTLy, 0);
        uvQuad.p3.set(uvTLx, uvBRy, 0);
        uvQuad.p4.set(uvBRx, uvBRy, 0);

        /* Calculate quad's size (vertices, not UV) */
        float sizeX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentX.get());
        float sizeY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentY.get());
        float TLx = (uvTLx - 0.5F) * sizeX;
        float TLy = -(uvTLy - 0.5F) * sizeY;
        float BRx = (uvBRx - 0.5F) * sizeX;
        float BRy = -(uvBRy - 0.5F) * sizeY;

        quad.p1.set(TLx, TLy, 0);
        quad.p2.set(BRx, TLy, 0);
        quad.p3.set(TLx, BRy, 0);
        quad.p4.set(BRx, BRy, 0);

        this.renderQuad(format, texture, shader, matrices, overlay, light, overlayColor, ui, picking, lighting);
    }

    private void renderQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking, QuadLighting lighting)
    {
        Color color = Color.white();

        color.mul(overlayColor);

        /* Everything the draw reads is copied: the quads are shared by every form and the stack belongs to the
         * caller, while a deferred draw is replayed later. */
        MatrixStack drawStack = new MatrixStack();
        float[] quadXY = {quad.p1.x, quad.p1.y, quad.p2.x, quad.p2.y, quad.p3.x, quad.p3.y, quad.p4.x, quad.p4.y};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};

        drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
        drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

        /* The matrix of the form before it faces the camera: the glint measures its pattern in that space */
        Matrix4f beforeFacing = new Matrix4f(drawStack.peek().getPositionMatrix());

        if (this.lookAt.billboard())
        {
            this.lookAt.capturePre(drawStack.peek().getPositionMatrix());
            this.lookAt.faceCamera(drawStack);
        }

        FlatGlintSpace space = FlatGlintSpace.of(beforeFacing, drawStack.peek().getPositionMatrix());

        /* The silhouette of a group of forms is being made: the image goes into it as it is */
        if (picking && OutlineBodyMask.drawing())
        {
            OutlineFlatPass.drawIntoMask(drawStack, quadXY, uvXY, texture);
        }

        /* The colour modifiers act on the image of the framebuffer like on a billboard: the opacity goes to the
         * colour, the effects are drawn as passes of the quad */
        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        /* The body takes the effects that reach the render layer 0; the outline takes the ones that reach it (see ShellGroupPasses) */
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = color.a;

        color.a = formPlan.alphaOfForm(color.a);

        ColorBounds bounds = VanillaFormColorPass.quadBounds(quadXY);
        ColorPassPlan plan = VanillaFormColorPass.glowEffectsOf(formPlan, bounds);
        ColorPassPlan luminous = VanillaFormColorPass.luminousAfterPack(formPlan, bounds);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        GlintTable shellGlint = picking ? null : GlintModifierPlans.tableOf(this.form);

        /* Capture while the parent's outline scope is active, even if the color draw is deferred. */
        ModelOutlineRenderer.get().captureLayer(() ->
        {
            RenderSystem.setShaderTexture(0, texture.id);

            return this.buildQuad(format, drawStack, color, quadXY, uvXY, overlay, light, lighting.frontNz());
        });
        /* The shells of the Outline (Geometry), in the silhouette of the Visual outlines that reach their render layers */
        OutlineFlatContour.captureShells(this.form, drawStack, quadXY, uvXY, texture, false);

        /* The shells that are faint or translucent go to a queue of their own (see FlatShellRoutes): the draw of the form leaves them out */
        Set<FlatShellRoutes.Key> routed = FlatShellRoutes.route(this.form, wholePlan, formOpacity, color.a, shellGlint, ui, picking, () -> this.faceDistanceSq(drawStack, quadXY),
            (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, false, light, pass.opacity(), ui || picking),
            (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, quadXY, uvXY, texture, false, pass.opacity(), light, ui || picking, space));

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(color.a, this.form.noshadingOpacity.get(), ui, picking, false, false, () -> this.faceDistanceSq(drawStack, quadXY),
            () ->
            {
                ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, false, light, pass.opacity(), ui || picking)));

                /* This draw is after the frame: it has nothing of the pack to follow, so its effects are the ones of the mod */
                VanillaFormColorPass.forcingNativePrograms(() -> this.drawEffects(formPlan.forLimb(null).visibleIn(bounds), bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, color, quadXY, uvXY, overlay, light, lighting));
            }))
        {
            return;
        }

        Runnable draw = () ->
        {
            /* The Outline (Geometry): before the body, in the same draw, so a soft queue replays it with the quad. The buffer changes every frame: its field is made every time */
            ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, false, light, pass.opacity(), ui || picking)));
            if (!SoftFlatDraw.hiddenBody(color.a, ui, picking))
            {
                this.drawEffects(plan, bounds, format, shader, texture, drawStack, color, quadXY, uvXY, overlay, light, lighting);
                this.drawGlint(glint, color.a, texture, drawStack, space, quadXY, uvXY, overlay, light);
            }
            ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, quadXY, uvXY, texture, false, pass.opacity(), light, ui || picking, space)));
            this.deferLuminous(luminous, bounds, texture, drawStack, color, quadXY, uvXY, overlay, light, lighting, ui, picking);
        };

        /* A soft quad is drawn later, back to front, sorted by where the camera looks at its face; it does not write depth. */
        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> this.faceDistanceSq(drawStack, quadXY), draw))
        {
            draw.run();
        }
        else if (BBSRendering.useIrisWorldEntityShader(true))
        {
            /* What is drawn after the pack composed the frame (the glint of a label) tests the depth of the scene, which a soft form did not write: the depth of the face and of its outline goes in
             * first, so what stands behind them is hidden (the colors are not touched) */
            SoftFlatDraw.deferPostComposite(ui, picking, true, () -> 1.0E30D, () -> VanillaFormColorPass.forcingNativePrograms(() ->
            {
                RenderSystem.colorMask(false, false, false, false);
                RenderSystem.depthMask(true);

                try
                {
                    OutlineFlatPass.drawDepth(this.form, drawStack, quadXY, uvXY, texture, false, light, color.a, ui || picking);
                    this.drawEffects(ColorPassPlan.EMPTY, bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, color, quadXY, uvXY, overlay, light, lighting);
                }
                finally
                {
                    RenderSystem.colorMask(true, true, true, true);
                    RenderSystem.depthMask(false);
                }
            }));
        }
    }

    /** The quad once per pass of the colour effects; with none it is the one draw there always was. */
    private void drawEffects(ColorPassPlan plan, ColorBounds bounds, VertexFormat format, Supplier<ShaderProgram> shader, Texture texture, MatrixStack drawStack, Color color, float[] quadXY, float[] uvXY, int overlay, int light, QuadLighting lighting)
    {
        VanillaFormColorPass.run(plan, bounds, drawStack, color, light, shader, this.quadDraw(format, shader, texture, drawStack, quadXY, uvXY, overlay, lighting));
    }

    /** The draw of the quad that the passes of the effects call: with the program the pass asks for, or the one of the form when it asks for none. */
    private ModelSurfaceColorPass.Draw quadDraw(VertexFormat format, Supplier<ShaderProgram> shader, Texture texture, MatrixStack drawStack, float[] quadXY, float[] uvXY, int overlay, QuadLighting lighting)
    {
        return (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                this.drawQuad(format, texture, shader, drawStack, shade, quadXY, uvXY, overlay, illumination, lighting);
            }
            else
            {
                this.drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, texture, () -> effect, drawStack, shade, quadXY, uvXY, overlay, illumination, lighting);
            }
        };
    }

    /**
     * The luminous paints of the form with a shader pack: flat color over the quad, drawn after the pack composed the frame with the programs of the
     * mod, with the depth of the scene (pulled a little toward the camera: a quad has no thickness to match the depth the pack left). Only the paints:
     * the quad itself was drawn by the pack.
     */
    private void deferLuminous(ColorPassPlan luminous, ColorBounds bounds, Texture texture, MatrixStack drawStack, Color color, float[] quadXY, float[] uvXY, int overlay, int light, QuadLighting lighting, boolean ui, boolean picking)
    {
        if (luminous.isEmpty() || ui || picking)
        {
            return;
        }

        SoftFlatDraw.deferPostComposite(ui, picking, true, () -> this.faceDistanceSq(drawStack, quadXY), () -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            RenderSystem.polygonOffset(-1F, -1F);
            RenderSystem.enablePolygonOffset();

            try
            {
                ModelSurfaceColorPass.renderAddedPasses(luminous, bounds, drawStack, VanillaFormColorPass.PLAIN, color,
                    this.quadDraw(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, quadXY, uvXY, overlay, lighting));
            }
            finally
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
            }
        }));
    }

    private static final int[] FRONT = {4, 2, 0, 4, 6, 2};
    private static final int[] BACK = {0, 2, 4, 2, 6, 4};

    /** The glint of the modifier over the image: the quad drawn again with the glint program, limited by the alpha of the image. */
    private void drawGlint(GlintTable glint, float opacity, Texture texture, MatrixStack drawStack, FlatGlintSpace space, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        /* Under a shader pack the program of the pack takes the glint: the Form mapping is the position on the quad (as the billboard writes it), not the texel of a buffer that is
         * sized for a screen (the pattern was tiny and repeated), and the alpha of the buffer limits it to what the content painted (as the mask of a recorded mesh does) */
        GlintModelPass.withDerivedNormals(() -> GlintModelPass.supportingFormUv(() -> GlintModelPass.withHullToForm(space.toForm(), () -> GlintModelPass.withViewToForm(space.viewToForm(), () -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, texture.id, light, (program, tint, illumination) ->
            this.drawGlintQuad(program, drawStack, space, quadXY, uvXY, overlay, illumination))))));
    }

    /** One glint pass: no texture of the form is bound and the blend is the one the glint pass set. */
    private void drawGlintQuad(Supplier<ShaderProgram> program, MatrixStack matrices, FlatGlintSpace space, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        /* The normals the program of the glint reads are the ones of the space that measures the pattern (see FlatGlintSpace) */
        MatrixStack normals = new MatrixStack();

        normals.peek().getPositionMatrix().set(matrix);
        normals.peek().getNormalMatrix().set(space.fromLocal());

        MatrixStack.Entry entry = normals.peek();
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        Color color = Color.white();

        gameRenderer.getLightmapTextureManager().enable();
        RenderSystem.setShader(program);

        VertexFormat format = program.get().getFormat();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, format);

        /* The Form mapping under a shader pack, when the program does not make it itself: the position on the quad is the UV, two units per block */
        boolean formUv = GlintModelPass.isFormUv();

        for (int i : FRONT)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, formUv ? quadXY[i] * 2F : uvXY[i], formUv ? quadXY[i + 1] * 2F : uvXY[i + 1], overlay, light, entry, 1F);
        }

        for (int i : BACK)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, formUv ? quadXY[i] * 2F : uvXY[i], formUv ? quadXY[i + 1] * 2F : uvXY[i + 1], overlay, light, entry, -1F);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());

        gameRenderer.getLightmapTextureManager().disable();
    }

    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private double faceDistanceSq(MatrixStack drawStack, float[] quadXY)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(drawStack.peek().getPositionMatrix());
        Vector3f p1 = eye.transformPosition(new Vector3f(quadXY[0], quadXY[1], 0F));
        Vector3f p2 = eye.transformPosition(new Vector3f(quadXY[2], quadXY[3], 0F));
        Vector3f p3 = eye.transformPosition(new Vector3f(quadXY[4], quadXY[5], 0F));

        return SoftSortKey.faceDistanceSq(
            new double[] {p1.x, p1.y, p1.z},
            new double[] {p2.x - p1.x, p2.y - p1.y, p2.z - p1.z},
            new double[] {p3.x - p1.x, p3.y - p1.y, p3.z - p1.z},
            new double[] {0D, 0D, 0D},
            new double[] {0D, 0D, -1D},
            SOFT_FACE_NEAR_BIAS
        );
    }

    private void drawQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light, QuadLighting lighting)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);

        /* The buffer is shown with the pixels it has: a filter left on its texture would blur a low resolution that is meant to pixelate */
        texture.setFilter(GL11.GL_NEAREST);
        texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);
        RenderSystem.setShader(shader);

        /* A glow sets the blend it needs (additive) and asks for a color brighter than a vertex holds: the quad is drawn once per unit of brightness and the
         * blend adds them. Anything else draws with the default blend */
        boolean glow = FlatQuadGlow.ownsBlend();
        boolean capture = FlatQuadGlow.isCapturing();
        float factor = glow ? FlatQuadGlow.factor(color) : 1F;
        int passes = glow && !capture ? FlatQuadGlow.passes(factor) : 1;

        /* Under a pack the brightness of a glow is the emission of the program (the pack blooms it in its color), when an adapter patched that program to take it:
         * then one draw with a color that fits, and the intensity as the boost; otherwise the passes give the brightness to the color */
        ShaderProgram boostProgram = glow && !capture && VanillaFormColorPass.usesPack() ? shader.get() : null;
        boolean boosted = boostProgram != null && PackEmission.supports(boostProgram);

        if (boosted)
        {
            passes = 1;
        }

        if (!glow)
        {
            RenderSystem.defaultBlendFunc();
        }

        /* The capture of a halo has no blend and writes the radiance as it is: the brightness goes in the color of the program, in one draw */
        float modulator = glow ? FlatQuadGlow.modulator(capture, boosted, factor) : 1F;

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        if (!capture)
        {
            RenderSystem.enableBlend();
        }

        /* Both faces of the quad are drawn. Its cull state is put back, or the forms drawn after it would inherit it; the lit quad of a body part
         * under a pack culls, as a billboard does, because without culling the pack keeps the darker winding */
        boolean previousCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* A quad that blends (a translucent form, a glow, a halo) draws one face only: with both, the two faces lie at the same depth and each adds its own */
        if (lighting.cullFaces() || glow || color.a < SoftOpacityPolicy.LIVE_DEPTH_WRITE)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        try (PackEmission boost = boosted ? new PackEmission(boostProgram, factor) : null)
        {
            for (int pass = 0; pass < passes; pass++)
            {
                BufferRenderer.drawWithGlobalProgram(this.buildQuad(format, matrices, capture || boosted ? FlatQuadGlow.scaled(color, factor) : glow ? FlatQuadGlow.pass(color, factor, pass) : color, quadXY, uvXY, overlay, light, lighting.frontNz()));
            }
        }
        finally
        {
            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }

            if (previousCull)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
    }

    private BuiltBuffer buildQuad(VertexFormat format, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light, float frontNz)
    {
        float backNz = -frontNz;

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry = matrices.peek();

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, format);

        /* Front */
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, frontNz);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, frontNz);
        this.fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, frontNz);

        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, frontNz);
        this.fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, frontNz);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, frontNz);

        /* Back */
        this.fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, backNz);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, backNz);
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, backNz);

        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, backNz);
        this.fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, backNz);
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, backNz);

        return builder.end();
    }

    private VertexConsumer fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float x, float y, Color color, float u, float v, int overlay, int light, MatrixStack.Entry entry, float nz)
    {
        if (format == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).light(light).color(color.r, color.g, color.b, color.a);
        }

        if (format == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).color(color.r, color.g, color.b, color.a);
        }

        return consumer.vertex(matrix, x, y, 0F).color(color.r, color.g, color.b, color.a).texture(u, v).overlay(overlay).light(light).normal(entry, 0F, 0F, nz);
    }
}
