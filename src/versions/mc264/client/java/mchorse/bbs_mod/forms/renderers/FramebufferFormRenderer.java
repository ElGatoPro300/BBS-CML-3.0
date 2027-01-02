package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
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
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.TexturedQuadPass;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.bevel.BevelGrounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesAbove;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.CardinalLighting;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import org.lwjgl.opengl.GL11;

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
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.TRIANGLES)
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
            .withShaderDefine("BBS_FX_DEF", BBSPrograms.getColorLimits().shaderEffects())
            .withShaderDefine("BBS_FX_MASKS_DEF", BBSPrograms.getColorLimits().masksPerEffect())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.TRIANGLES)
            .build());
    /* The quad already emits opposite normals for its two sides. Vanilla's PER_FACE_LIGHTING would invert the back side a second time. */
    private static final RenderPipeline LIT_COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(BbsRenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer_lit"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.TRIANGLES)
            .build());

    private static final RenderPipeline UNLIT_COMPOSITE = BbsRenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/framebuffer_unlit"))
            .withVertexShader("core/position_tex_color")
            .withFragmentShader("core/position_tex_color")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.TRIANGLES)
            .build());

    private IEntity entity = new StubEntity();

    /** When the second attachment is tried again after a fill whose models had no specular texture (see FramebufferEmission). */
    private long emissionRetryAt;

    /** What the last draw knew of the camera, for the billboard and the camera content (and for the matrices of the gizmos). */
    private final FramebufferLookAtState lookAt = new FramebufferLookAtState();
    /** Around what was drawn last, in the space of the root of the form. */
    private ColorBounds drawn = VanillaFormColorPass.CUBE;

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
                MatrixCache childMatrices = new MatrixCache().framebufferContentRaw(matrices.isFramebufferContentRaw()).unsolved(matrices.isUnsolved());
                PoseStack fboStack = new PoseStack();

                fboStack.pushPose();

                if (applyLookAt && cameraContent)
                {
                    this.lookAt.orientContent(fboStack);
                }

                MatrixStackUtils.applyTransform(fboStack, this.bodyPartTransform(part, null));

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

                    Matrix4f mappedA = child.hasOwnAttachment() ? new Matrix4f(composer).mul(child.attachment()) : null;

                    matrices.put(fullPath, new MatrixCacheEntry(mappedM, mappedO, child.evaluatedRotation(), mappedA, child.move()));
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

            DepthConvention.depthCloserOrEqual();
            stack.pushPose();

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.mulPose(Axis.YN.rotationDegrees(180F));
            stack.last().normal().getScale(Vectors.EMPTY_3F);
            stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            this.renderBodyParts(new FormRenderingContext()
                .set(FormRenderType.ENTITY, this.entity, stack, LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY, context.getTransition())
                .inUI());

            stack.popPose();
            GlState.depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
        Framebuffer framebuffer = pool.get(
            FramebufferView.edge(this.form.width.get(), this.form.viewExtentX.get()),
            FramebufferView.edge(this.form.height.get(), this.form.viewExtentY.get()));
        FramebufferLease lease = new FramebufferLease(pool, framebuffer);

        /* The form is the image, and it is drawn here */
        context.stack.pushPose();

        Matrix4f undeformed = context.deform(this.geometry.whole());
        Matrix4f hanging = context.hanging;

        /* What is in the image is not in the scene, so nothing there is constrained */
        context.hanging = null;

        try
        {
            this.renderFramebuffer(context, framebuffer, lease);
        }
        finally
        {
            context.hanging = hanging;
            context.undeform(undeformed);
            context.stack.popPose();
            lease.release();
        }
    }

    private void renderFramebuffer(FormRenderingContext context, Framebuffer framebuffer, FramebufferLease lease)
    {
        boolean savedCullEnabled = GlState.isCullEnabled();

        Matrix4f undeformed = context.getUndeformed();
        Matrix4f shape = undeformed == null ? null : new Matrix4f(undeformed).invert();
        GeometryStream stream = this.geometry.stream(context.stack.last().pose());
        Matrix4f stretch = this.form.billboard.get() ? context.pose() : null;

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
            Supplier<GpuProgram> shader = context.isPicking()
                ? Programs.lazy(PICK_COMPOSITE)
                : shading ? Programs.lazy(irisPack ? COMPOSITE : LIT_COMPOSITE)
                : Programs.lazy(UNLIT_COMPOSITE);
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

            /* Keep this pooled framebuffer active until every deferred draw that samples it finishes. */
            try (SoftTransparency.RetainScope retain = BBSModClient.getSoftTransparency().retainSubmissions(lease::retain))
            {
                Texture emitted = emission;

                /* Only the image: nothing is done to what is in it */
                FormUtilsClient.getProvider().deforming(stream, () -> this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, this.imageColor(context), preview, context.isPicking(), lighting, emitted, stretch, shape));
            }
        }
        finally
        {
            if (savedCullEnabled)
            {
                GlState.enableCull();
            }
            else
            {
                GlState.disableCull();
            }
        }
    }

    /** Restores the caller's draw state after emission cleanup, before drawing the buffer in the world. */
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
                            ModelOutlineRenderer.get().renderTarget(() -> BevelGrounds.without(() -> this.renderIsolatedBodyParts(context, bakeWorldLighting)));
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

    /** In a copy that only shows something of what is inside, the image is what shows it. */
    private int imageColor(FormRenderingContext context)
    {
        CopyReach.Shown shown = context.shown(this.form);

        return shown == null || shown.isHidden() ? context.color : Colors.mulA(context.color, shown.opacity());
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

        this.eachBodyPart(context, (part) ->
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
        });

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

    @Override
    protected boolean facesCamera()
    {
        return this.form.billboard.get();
    }

    /** Its two sides. */
    @Override
    public int faceCount()
    {
        return 2;
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        DrawnParts.add(out, bone, this.drawn, root);
    }

    /** The one of what is in the image. */
    @Override
    public int averageColor()
    {
        List<BodyPart> parts = this.form.parts.getAllTyped();
        int[] colors = new int[parts.size()];
        float[] areas = new float[colors.length];

        for (int i = 0; i < colors.length; i++)
        {
            Form form = parts.get(i).getForm();
            FormRenderer<?> renderer = form == null || !form.visible.get() ? null : FormUtilsClient.getRenderer(form);

            colors[i] = renderer == null ? -1 : renderer.averageColor();
            areas[i] = 1F;
        }

        return AverageColors.together(colors, areas);
    }

    /** They are in the image, and that is what is drawn. */
    @Override
    protected void measureBodyParts(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {}

    /** In the image nothing was done to them yet. */
    @Override
    protected GeometryAbove geometryAbove(BodyPart part, Transform transform, FormRenderingContext context)
    {
        return GeometryAbove.NONE;
    }

    @Override
    protected MotionLinesAbove linesAbove(BodyPart part, MotionLinesAbove above)
    {
        return MotionLinesAbove.NONE;
    }

    /**
     * @param stretch what the geometry modifiers do to the image once it faces the camera, or {@code null}
     * @param shape   what they do to it as one thing, whether it faces the camera or not, or {@code null}
     */
    private void renderModel(Texture texture, VertexFormat format, Supplier<GpuProgram> shader, PoseStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking, QuadLighting lighting, Texture emission, Matrix4f stretch, Matrix4f shape)
    {
        float sizeX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentX.get());
        float sizeY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentY.get());
        float halfX = 0.5F * sizeX;
        float halfY = 0.5F * sizeY;

        float[] quadXY = {-halfX, halfY, halfX, halfY, -halfX, -halfY, halfX, -halfY};

        this.drawn = VanillaFormColorPass.quadBounds(quadXY);

        float[] uvXY = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};

        PoseStack drawStack = ShapedStack.of(matrices, shape);
        Matrix4f beforeFacing = new Matrix4f(drawStack.last().pose());

        if (this.lookAt.billboard())
        {
            this.lookAt.capturePre(drawStack.last().pose());
            this.lookAt.faceCamera(drawStack);
        }

        MatrixStackUtils.stretch(drawStack, stretch);

        FlatGlintSpace space = FlatGlintSpace.of(beforeFacing, drawStack.last().pose());
        Color color = Color.white();

        color.mul(overlayColor);

        TexturedQuadPass.submit(new TexturedQuadPass.Spec(
            this.form, format, texture, shader, drawStack, color, quadXY, uvXY, overlay, light,
            ui, picking, false, true, false, false,
            lighting.frontNz(), lighting.cullFaces(), space, null, emission
        ));
    }

    /**
     * Reference-counted hold on a pooled framebuffer so deferred soft or post-composite
     * draws can sample its textures without another framebuffer form overwriting them first.
     */
    private static final class FramebufferLease
    {
        private final FramebufferPool pool;
        private final Framebuffer framebuffer;
        private int refs = 1;

        private FramebufferLease(FramebufferPool pool, Framebuffer framebuffer)
        {
            this.pool = pool;
            this.framebuffer = framebuffer;
        }

        private Runnable retain()
        {
            this.refs += 1;

            boolean[] released = {false};

            return () ->
            {
                if (!released[0])
                {
                    released[0] = true;
                    this.release();
                }
            };
        }

        private void release()
        {
            if (this.refs <= 0)
            {
                return;
            }

            this.refs -= 1;

            if (this.refs == 0)
            {
                this.pool.release(this.framebuffer);
            }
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
        private final Matrix4f prevUndeformed;
        private final RenderPassState state;
        private final boolean prevForceDoubleSided;

        private OffscreenScope(FormRenderingContext context, Framebuffer framebuffer, float halfX, float halfY, boolean bakeWorldLighting, FramebufferLookAtState lookAt)
        {
            this.context = context;
            this.prevLight = context.light;
            this.prevUndeformed = context.getUndeformed();
            this.state = new RenderPassState();
            this.prevForceDoubleSided = GlState.isForceDoubleSided();

            /* Flipped ortho Y reverses triangle winding; RenderPearl pipelines use back-face culling so disable culling for the fill. */
            GlState.setForceDoubleSided(true);

            prepareContentLighting(bakeWorldLighting, lookAt);

            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), -halfX, halfX, halfY, -halfY, -500F, 500F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();

            framebuffer.apply();
            GlState._disableScissorTest();
            RenderTypeDrawScissor.disable();
            DepthConvention.clearColorAndDepth();

            context.stack.pushPose();
            context.stack.last().pose().identity();
            context.stack.last().normal().identity();
            /* The image has a space of its own, where nothing was done to what is in it */
            context.undeform(null);

            if (lookAt.content())
            {
                lookAt.orientContent(context.stack);
            }

            if (!bakeWorldLighting)
            {
                context.light = LightTexture.FULL_BRIGHT;
            }

            GlState.enableBlend();
            GlState.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlState.enableDepthTest();
            DepthConvention.depthCloserOrEqual();
        }

        @Override
        public void close()
        {
            this.context.light = this.prevLight;
            this.context.stack.popPose();
            this.context.undeform(this.prevUndeformed);

            RenderSystem.getModelViewStack().popMatrix();
            GlState.setForceDoubleSided(this.prevForceDoubleSided);
            this.state.close();
        }
    }
}
