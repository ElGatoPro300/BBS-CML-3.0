package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.utils.FramebufferView;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatGlintSpace;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.TexturedQuadPass;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.CardinalLighting;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class FramebufferFormRenderer extends FormRenderer<FramebufferForm>
{
    private static final RenderPipeline PICK_COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer_pick"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withShaderDefine("BBS_PICK_TEXTURE")
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private static final RenderPipeline COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_FX_LAYOUT)
            .withBindGroupLayout(PipelineSnippets.BBS_MASK_TEXTURE)
            .withBindGroupLayout(PipelineSnippets.FRAMEBUFFER_MATERIAL_TEXTURES)
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withShaderDefine("BBS_FRAMEBUFFER")
            .withShaderDefine("BBS_FX_DEF", BBSShaders.getColorLimits().shaderEffects())
            .withShaderDefine("BBS_FX_MASKS_DEF", BBSShaders.getColorLimits().masksPerEffect())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());
    /* The quad already emits opposite normals for its two sides. Vanilla's PER_FACE_LIGHTING would invert the back side a second time. */
    private static final RenderPipeline LIT_COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(BbsRenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer_lit"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private static final RenderPipeline UNLIT_COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer_unlit"))
            .withVertexShader("core/position_tex_color")
            .withFragmentShader("core/position_tex_color")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private IEntity entity = new StubEntity();

    /** When the second attachment is tried again after a fill whose models had no specular texture (see FramebufferEmission). */
    private long emissionRetryAt;

    /** What the last draw knew of the camera, for the billboard and the camera content (and for the matrices of the gizmos). */
    private final FramebufferLookAtState lookAt = new FramebufferLookAtState();

    public FramebufferFormRenderer(FramebufferForm form)
    {
        super(form);
    }

    /**
     * Maps a point from offscreen ortho space ({@code setOrtho(-1, 1, 1, -1, â€¦)}) to the
     * textured quad's local XY used in {@link #renderModel} â€” must match gizmo origins.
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
    public void collectMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.pushPose();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.last().pose());
        stack.popPose();

        boolean billboard = this.form.billboard.get();
        boolean cameraContent = this.form.cameraContent.get();
        boolean applyLookAt = (billboard || cameraContent) && this.lookAt.ensureSample(entity, transition);

        stack.pushPose();
        this.applyTransforms(stack, false, transition);

        if (applyLookAt && billboard)
        {
            this.lookAt.applyBillboardToGizmo(stack);
        }

        mm.set(stack.last().pose());
        matrices.put(prefix, mm, oo);

        Matrix4f fboToQuad = this.createFboToQuadLocalMatrix();
        /* The layout of what is inside is asked in the space of the buffer, which the quad flattens: there is no way back from that */
        Matrix4f composer = matrices.isFramebufferContentRaw() ? new Matrix4f() : new Matrix4f(mm).mul(fboToQuad);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                MatrixCache childMatrices = new MatrixCache().framebufferContentRaw(matrices.isFramebufferContentRaw());
                PoseStack fboStack = new PoseStack();

                fboStack.pushPose();

                if (applyLookAt && cameraContent)
                {
                    this.lookAt.orientContent(fboStack);
                }

                MatrixStackUtils.applyTransform(fboStack, part.transform.get());

                FormUtilsClient.collectMatrices(form, entity, fboStack, childMatrices, "", transition);

                fboStack.popPose();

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

        stack.popPose();
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        if (this.form.parts.getAll().isEmpty())
        {
            int size = 32;

            context.batcher.sizedIcon(Icons.PLAYER, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
        }
        else
        {
            PoseStack stack = new PoseStack();
            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            stack.pushPose();

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.rotate(Axis.YN.rotationDegrees(180F));
            stack.last().normal().getScale(Vectors.EMPTY_3F);
            stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            this.renderBodyParts(new FormRenderingContext()
                .set(FormRenderType.ENTITY, this.entity, stack, LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY, context.getTransition())
                .inUI());

            stack.popPose();
            GlState._depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
        Framebuffer framebuffer = pool.get(
            FramebufferView.edge(this.form.width.get(), this.form.viewExtentX.get()),
            FramebufferView.edge(this.form.height.get(), this.form.viewExtentY.get()));

        try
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
        boolean openGl = GlState.isOpenGl();
        boolean savedCullEnabled = openGl ? GL11.glIsEnabled(GL11.GL_CULL_FACE) : GlState.isCullEnabled();
        int savedCullFace = openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;

        /* Before the fill resets the matrix: where the form is and how it is turned in the world */
        this.lookAt.capture(context, this.form.billboard.get(), this.form.cameraContent.get(), new Matrix4f(context.stack.last().pose()));

        boolean preview = context.ui || context.type == FormRenderType.ITEM_INVENTORY && !context.framebufferContent;
        boolean noshading = this.form.noshadingOpacity.get();
        boolean irisPack = BBSRendering.isIrisShadersEnabled();
        boolean asBodyPart = context.isBodyPart();
        boolean bakeWorldLighting = !preview && !irisPack && !noshading && !asBodyPart;
        boolean shading = !noshading && !context.isPicking() && !preview && (irisPack || asBodyPart);
        /* The emission of what is inside: the buffer is filled with a second attachment, written by the program of the model (see FramebufferEmission) */
        boolean emissive = shading && irisPack && FramebufferEmission.wants(context) && System.currentTimeMillis() >= this.emissionRetryAt;

        try
        {
            this.fillFramebuffer(context, framebuffer, bakeWorldLighting, emissive);

            VertexFormat format = shading || context.isPicking()
                ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.POSITION_TEX_COLOR;
            Supplier<GlProgram> shader = context.isPicking()
                ? BBSShaders.vanilla(PICK_COMPOSITE)
                : shading ? BBSShaders.vanilla(irisPack ? COMPOSITE : LIT_COMPOSITE)
                : BBSShaders.vanilla(UNLIT_COMPOSITE);
            /* The sign of the front normal is the one of the program that lights the quad: the entity program of the pack (shading under a pack) takes 1, and a program of BBS takes -1 for a body part. With
             * No shading under a pack the quad is drawn after the frame with the program of BBS, so it takes the sign of that one and not the one of the pack */
            boolean packLit = shading && irisPack;
            /* With the PBR of the buffer given to the pack (roughness, reflectance, normals) the quad is drawn with one face at each pixel: its two faces lie at the same depth and the pack lights each with its own
             * frame of the normal map (mirrored on the back one), so drawn both they fought where the surface was reflective */
            boolean pbr = emissive && FramebufferEmission.found();
            QuadLighting lighting = new QuadLighting(asBodyPart && !packLit ? -1F : 1F, packLit && (asBodyPart || pbr));
            Texture emission = null;

            /* The roughness and the reflectance of what was just written reach the pack through the holder of the buffer; a fill with no second attachment leaves them out */
            if (irisPack)
            {
                FramebufferEmission.publish(framebuffer, emissive && FramebufferEmission.found());
            }

            if (emissive)
            {
                if (FramebufferEmission.found())
                {
                    emission = FramebufferEmission.texture(framebuffer);
                }
                else
                {
                    /* Nothing inside has a specular texture: the form goes on without the second attachment for a while */
                    this.emissionRetryAt = FramebufferEmission.nextProbe();
                }
            }

            this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, context.color, preview, context.isPicking(), lighting, emission);
        }
        finally
        {
            if (savedCullEnabled)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            if (openGl)
            {
                GL11.glCullFace(savedCullFace);
            }
        }
    }

    /** Restores the caller's GL state after emission cleanup, before drawing the buffer in the world. */
    private void fillFramebuffer(FormRenderingContext context, Framebuffer framebuffer, boolean bakeWorldLighting, boolean emissive)
    {
        try (RenderPassState state = new RenderPassState(BBSRendering.isIrisShadersEnabled()))
        {
            float halfX = FramebufferView.extent(this.form.viewExtentX.get());
            float halfY = FramebufferView.extent(this.form.viewExtentY.get());

            FramebufferEmission.enterFill();

            if (emissive)
            {
                FramebufferEmission.begin(framebuffer);
            }

            try (OffscreenScope scope = new OffscreenScope(context, framebuffer, halfX, halfY, bakeWorldLighting, this.lookAt))
            {
                /* The forms inside are drawn into the framebuffer, apart from the group of the form that holds this one: their silhouette is not on its screen. The quad is not inside: it is a part of that group and its
                 * outline is cut by the silhouette of the whole group like the one of any other form */
                Runnable fill = () ->
                {
                    /* The second attachment was cleared by the scope: from here only the program of the model may write it */
                    FramebufferEmission.startFill();

                    /* The translucent forms inside are queued as in the world, but into a queue of this buffer: they are drawn back to front over the rest when it is filled, not in the frame of the world,
                     * where they would end up behind everything */
                    SoftTransparency soft = BBSModClient.getSoftTransparency();
                    boolean nested = !soft.getQueue().isFlushing();
                    List<SoftBatch.Entry<SoftDrawEntry>> held = nested ? soft.getQueue().hold() : null;

                    try (OutlineGroupShells.Scope shells = OutlineGroupShells.isolate())
                    {
                        if (context.isPicking())
                        {
                            StencilFormFramebuffer.withTarget(framebuffer, () -> this.renderIsolatedBodyParts(context, bakeWorldLighting));
                        }
                        else
                        {
                            ModelOutlineRenderer.get().renderTarget(() -> this.renderIsolatedBodyParts(context, bakeWorldLighting));
                        }
                    }
                    finally
                    {
                        if (nested)
                        {
                            soft.getScheduler().flushNested();
                            soft.getQueue().restore(held);
                        }
                    }
                };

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
                FramebufferEmission.exitFill();

                if (emissive)
                {
                    FramebufferEmission.end(framebuffer);
                }
            }
        }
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
            prepareContentLighting(bakeWorldLighting, this.lookAt);

            try
            {
                this.renderBodyPart(part, context);
            }
            finally
            {
                BBSRendering.restoreWorldRenderState();
            }
        }

        prepareContentLighting(bakeWorldLighting, this.lookAt);
    }

    private static void prepareContentLighting(boolean bakeWorldLighting, FramebufferLookAtState lookAt)
    {
        BBSRendering.prepareVanillaEntityLighting();

        if (bakeWorldLighting)
        {
            Matrix3f view = lookAt.contentViewRotation();

            if (view == null)
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }
            else
            {
                Minecraft client = Minecraft.getInstance();
                boolean darkened = client.level != null
                    && client.level.dimensionType().cardinalLightType() == CardinalLighting.Type.NETHER;

                FormLighting.get().world(view, darkened);
            }
        }
        else
        {
            FormLighting.get().framebuffer();
        }
    }

    private void renderModel(Texture texture, VertexFormat format, Supplier<GlProgram> shader, PoseStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking, QuadLighting lighting, Texture emission)
    {
        float sizeX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentX.get());
        float sizeY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentY.get());
        float halfX = 0.5F * sizeX;
        float halfY = 0.5F * sizeY;

        float[] quadXY = {-halfX, halfY, halfX, halfY, -halfX, -halfY, halfX, -halfY};
        float[] uvXY = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};

        PoseStack drawStack = SoftFlatDraw.copyOf(matrices);
        Matrix4f beforeFacing = new Matrix4f(drawStack.last().pose());

        if (this.lookAt.billboard())
        {
            this.lookAt.capturePre(drawStack.last().pose());
            this.lookAt.faceCamera(drawStack);
        }

        FlatGlintSpace space = FlatGlintSpace.of(beforeFacing, drawStack.last().pose());
        Color color = Color.white();

        color.mul(overlayColor);

        TexturedQuadPass.submit(new TexturedQuadPass.Spec(
            this.form, format, texture, shader, drawStack, color, quadXY, uvXY, overlay, light,
            ui, picking, false, true, false, false,
            lighting.frontNz(), lighting.cullFaces(), space
        ));

        /* What the model forms inside wrote in the second attachment is added over the quad with the emission boost of the pack, so only that blooms */
        if (emission != null)
        {
            TexturedQuadPass.drawEmission(emission, drawStack, quadXY, uvXY, lighting.frontNz(), color.a);
        }
    }

    /** How the quad that shows the buffer is lit: the sign of its front normal, and whether it culls its faces. */
    private record QuadLighting(float frontNz, boolean cullFaces)
    {}

    /** Lightweight GL/RenderSystem scope for rendering body parts into an offscreen FBO. */
    private static final class OffscreenScope implements AutoCloseable
    {
        private final FormRenderingContext context;
        private final int prevLight;
        private final RenderPassState state;
        private final boolean openGl;
        private final int cullFace;
        private final boolean prevForceDoubleSided;

        private OffscreenScope(FormRenderingContext context, Framebuffer framebuffer, float halfX, float halfY, boolean bakeWorldLighting, FramebufferLookAtState lookAt)
        {
            this.context = context;
            this.prevLight = context.light;
            this.state = new RenderPassState();
            this.openGl = GlState.isOpenGl();
            this.cullFace = this.openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;
            this.prevForceDoubleSided = GlState.isForceDoubleSided();

            if (this.openGl)
            {
                GL30.glCullFace(GL30.GL_FRONT);
            }
            else
            {
                /* Flipped ortho Y reverses triangle winding; RenderPearl pipelines use back-face culling so disable culling for the fill. */
                GlState.setForceDoubleSided(true);
            }

            prepareContentLighting(bakeWorldLighting, lookAt);

            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), -halfX, halfX, halfY, -halfY, -500F, 500F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();

            framebuffer.apply();
            GlState._disableScissorTest();
            RenderTypeDrawScissor.disable();
            GlState._colorMask(15);
            if (this.openGl)
            {
                /* Clear uses the indexed mask even if Minecraft cached the scalar mask as open. */
                GL11.glColorMask(true, true, true, true);
                GlState._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                DepthConvention.clearDepthAttachment();
            }
            else
            {
                DepthConvention.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            }

            context.stack.pushPose();
            context.stack.last().pose().identity();
            context.stack.last().normal().identity();

            if (lookAt.content())
            {
                lookAt.orientContent(context.stack);
            }

            if (!bakeWorldLighting)
            {
                context.light = LightTexture.FULL_BRIGHT;
            }

            GlState._enableBlend(0);
            GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlState._enableDepthTest();
            DepthConvention.depthCloserOrEqual();
        }

        @Override
        public void close()
        {
            this.context.light = this.prevLight;
            this.context.stack.popPose();
            RenderSystem.getModelViewStack().popMatrix();
            if (this.openGl)
            {
                GL11.glCullFace(this.cullFace);
            }
            else
            {
                GlState.setForceDoubleSided(this.prevForceDoubleSided);
            }
            this.state.close();
        }
    }
}
