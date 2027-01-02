package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftSlices;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineStructureHull;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureBaker;
import mchorse.bbs_mod.forms.structure.StructureBlockEntities;
import mchorse.bbs_mod.forms.structure.StructureColor;
import mchorse.bbs_mod.forms.structure.StructureDecorEntities;
import mchorse.bbs_mod.forms.structure.StructureFilter;
import mchorse.bbs_mod.forms.structure.StructureGpuBuffer;
import mchorse.bbs_mod.forms.structure.StructureHidden;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureMatter;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.forms.structure.StructureSoftDraw;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.BlockState;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * FormRenderer orchestrator for StructureForm: replays baked structure buffers
 * and delegates block entities, outline hulls, and soft draws to dedicated collaborators.
 */
public class StructureFormRenderer extends FormRenderer<StructureForm>
{
    private String lastStructure;
    private String lastBiome;
    private int lastGeneration = -1;
    private boolean lastRenderFluid;
    private int lastPaletteIndex;
    private BlockGridLayout lastCopies;
    private String lastBlockOverrides = "";
    private String lastHiddenBlocks = "";
    private boolean lastSkyOcclusion;
    private boolean lastCapCutFaces;
    private StructureFilter.DiscreteKey lastCapKey;

    private StructureRenderData baseData;
    private StructureRenderData data;
    private StructureRenderWorld world;
    private StructureRenderWorld bakeWorld;
    private BakedStructure baked;
    /** What is drawn: the same, or with its edges rounded. The outline is of the first one. */
    private BakedStructure shown;
    private BevelPlan shownBevel;
    private BakedStructure shownOf;
    /** The average color of the blocks, and which ones it is of. */
    private StructureRenderData averagedData;
    private int average;

    private StructureMatter matter;

    private final Vector3f offset = new Vector3f();
    private final StructureSoftDraw softDraw = new StructureSoftDraw();
    private final OutlineStructureHull outlineHull = new OutlineStructureHull();
    private final StructureBlockEntities blockEntities = new StructureBlockEntities();
    private final StructureDecorEntities decorEntities = new StructureDecorEntities();
    private final StructureGpuBuffer gpuBuffer = new StructureGpuBuffer();

    public StructureFormRenderer(StructureForm form)
    {
        super(form);
    }

    private void ensureData()
    {
        int generation = StructureManager.getGeneration();
        String structure = this.form.structure.get();
        String biome = this.form.biome.get();
        boolean renderFluid = this.form.renderFluid.get();
        int paletteIndex = this.form.paletteIndex.get();
        String overrides = this.form.blockOverrides.get();
        String hidden = this.form.hiddenBlocks.get();
        boolean skyOcclusion = this.form.skyOcclusion.get();

        if (generation != this.lastGeneration || !Objects.equals(structure, this.lastStructure))
        {
            this.lastGeneration = generation;
            this.lastStructure = structure;
            this.reset();
        }

        if (this.baseData == null)
        {
            this.baseData = StructureManager.get(structure);

            if (this.baseData == null)
            {
                return;
            }
        }

        BlockGridLayout copies = BlockGridLayout.from(this.form);
        boolean variantChanged = this.data == null
            || !copies.equals(this.lastCopies)
            || paletteIndex != this.lastPaletteIndex
            || !Objects.equals(overrides, this.lastBlockOverrides)
            || !Objects.equals(hidden, this.lastHiddenBlocks);

        if (variantChanged)
        {
            this.lastPaletteIndex = paletteIndex;
            this.lastBlockOverrides = overrides;
            this.lastHiddenBlocks = hidden;
            this.lastCopies = copies;
            this.data = this.baseData.withVariant(paletteIndex, overrides).repeated(copies).without(StructureHidden.parse(hidden));
            this.world = null;
            this.bakeWorld = null;
            this.baked = null;
            this.lastCapKey = null;
            this.gpuBuffer.delete();
            this.outlineHull.delete();
            this.blockEntities.reset();
            this.decorEntities.reset();
        }

        if (this.world == null || !Objects.equals(biome, this.lastBiome)
            || renderFluid != this.lastRenderFluid
            || skyOcclusion != this.lastSkyOcclusion)
        {
            this.lastBiome = biome;
            this.lastRenderFluid = renderFluid;
            this.lastSkyOcclusion = skyOcclusion;
            this.world = new StructureRenderWorld(this.data, biome, skyOcclusion);
            this.bakeWorld = null;
            this.baked = null;
            this.lastCapKey = null;
            this.gpuBuffer.delete();
        }
    }

    private void reset()
    {
        this.baseData = null;
        this.data = null;
        this.world = null;
        this.bakeWorld = null;
        this.baked = null;
        this.lastCapCutFaces = false;
        this.lastCapKey = null;
        this.gpuBuffer.delete();
        this.outlineHull.delete();
        this.blockEntities.reset();
        this.decorEntities.reset();
    }

    private Vector3f getOffset()
    {
        if (this.data == null)
        {
            return this.offset.set(0F, 0F, 0F);
        }

        Vec3i size = this.data.size;

        return this.offset.set(-size.getX() / 2F, 0F, -size.getZ() / 2F);
    }

    private StructureFilter ensureBaked(StructureFilter filter)
    {
        boolean capActive = this.form.capCutFaces.get() && filter != null && filter.isActive();
        StructureFilter.DiscreteKey capKey = capActive ? filter.discreteKey(this.data.getBlockCount()) : null;
        boolean capChanged = capActive != this.lastCapCutFaces || !Objects.equals(capKey, this.lastCapKey);

        if (this.baked == null || this.bakeWorld == null || !this.baked.isValidFor(this.bakeWorld) || capChanged)
        {
            this.lastCapCutFaces = capActive;
            this.lastCapKey = capKey;
            this.gpuBuffer.delete();
            this.outlineHull.delete();

            if (capActive)
            {
                StructureRenderData sliced = this.data.filtered(filter);
                StructureRenderWorld slicedWorld = new StructureRenderWorld(sliced, this.form.biome.get(), this.form.skyOcclusion.get());

                this.bakeWorld = slicedWorld;
                this.baked = StructureBaker.bake(sliced, slicedWorld, this.form.renderFluid.get());
            }
            else
            {
                this.bakeWorld = this.world;
                this.baked = StructureBaker.bake(this.data, this.world, this.form.renderFluid.get());
            }
        }

        this.round();

        return capActive ? StructureFilter.NONE : filter;
    }

    private void round()
    {
        BevelPlan bevel = FormBevels.of(this.form, List::of, (bone) -> null);

        if (this.shownOf != this.baked || !Objects.equals(bevel, this.shownBevel))
        {
            this.shownOf = this.baked;
            this.shownBevel = bevel;
            this.shown = bevel == null || this.baked == null ? this.baked : this.baked.rounded(bevel.whole() / 16F, bevel.segments());
            this.gpuBuffer.delete();
        }
    }

    private Runnable glintOf(PoseStack stack, BakedStructure baked, Color tintColor, int light, int tint, StructureFilter filter)
    {
        GlintTable table = GlintModifierPlans.bodyTableOf(this.form);

        return table == null || table.isEmpty() ? null : () -> this.renderGlint(baked, stack, FormUtilsClient.getProvider(), table, tintColor.a, light, tint, filter);
    }

    private void renderGlint(BakedStructure baked, PoseStack stack, CustomVertexConsumerProvider consumers, GlintTable table, float opacity, int light, int tint, StructureFilter filter)
    {
        GlintAtlasPass.render(table, opacity, stack, false, light, () ->
        {
            baked.render(stack.last(), consumers, light, tint, false, filter);
            consumers.endBatch();
        }, (program, style, glint, mask) ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> GlintAtlasPass.setup(program, style, glint, mask));

            try
            {
                baked.render(stack.last(), consumers, light, tint, false, filter);
                consumers.endBatch();
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
                GlintAtlasPass.finish();
            }
        });
    }

    private void drawBlocks(Color shade, int illumination, GpuProgram effect, Consumer<RenderType> hook, PoseStack stack, CustomVertexConsumerProvider consumers, boolean picking, boolean active, StructureFilter filter)
    {
        /* An outline (Visual) is made from the layers the game draws, and the buffer is not one: with it the same layers are drawn from the CPU */
        ModelOutlineRenderer outline = ModelOutlineRenderer.get();
        boolean plain = !picking && !active && effect == null && hook == null && (filter == null || !filter.isActive());

        if (plain && StructureGpuBuffer.canBeUsed() && this.gpuBuffer.draw(this.shown, stack, illumination, shade))
        {
            return;
        }

        if (plain && this.shown.drawHoled(stack, consumers, illumination, shade))
        {
            return;
        }

        /* A glow inside a framebuffer form: its brightness past 1 does not fit in the color of a vertex (a byte a channel), so the vertices carry the unit color and the program multiplies the gain back */
        float effectGain = effect != null && FramebufferEmission.filling() ? MobPackColorPass.gainOf(shade) : 1F;

        if (effect != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                GlState.enableBlend();
                Programs.use(effect);

                /* A framebuffer form being filled (with or without a pack): the effect writes or darkens its second attachment and keeps the alpha of the buffer (see FramebufferEmission) */
                FramebufferEmission.onProgram(effect);
                MobPackColorPass.applyGain(effectGain);

                if (effect == BBSPrograms.getSurfaceEmission(true))
                {
                    GlState.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GlState.depthMask(false);
                    DepthConvention.depthCloserOrEqual();
                }
            });
        }
        else if (hook != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat(hook);
        }

        /* A framebuffer form being filled, and the atlas of the blocks has PBR: the blocks are drawn with the program of the model, which writes the attachments (see FramebufferEmission). Its diffuse
         * shades the faces, like the entity layers do */
        boolean pbr = effect == null && hook == null && !picking && FramebufferEmission.filling();

        if (pbr)
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (FramebufferEmission.claimTexture(DrawLook.getTexture(0)))
                {
                    GpuProgram model = BBSPrograms.getModel();

                    GlState.enableBlend();
                    Programs.use(BBSPrograms::getModel);
                    FramebufferEmission.prepareMeshProgram(model);
                    FramebufferEmission.setNoDiffuse(model, false);
                    FramebufferEmission.onProgram(model);
                }
                else if (Programs.current() != null)
                {
                    /* A layer with another program covers the emission drawn under it (see FramebufferEmission) */
                    FramebufferEmission.coverOpacity(shade.a);
                    FramebufferEmission.onProgram(Programs.current());
                }
            });
        }

        try
        {
            int color = (effectGain == 1F ? shade : MobPackColorPass.unitOf(shade, effectGain)).getARGBColor();
            boolean filtered = filter != null && filter.isActive();

            outline.withMesh(filtered ? null : this.shown, stack.last().pose().determinant() < 0F, () ->
            {
                this.shown.render(stack.last(), consumers, illumination, color, picking, filter);
                consumers.endBatch();
            });
        }
        finally
        {
            FramebufferEmission.afterDraw();

            if (effectGain != 1F)
            {
                DrawLook.setColor(1F, 1F, 1F, 1F);
            }

            if (effect != null || hook != null || pbr)
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
        }
    }

    /** From its origin to its size, or {@code null} while it is not loaded. */
    public ColorBounds getBounds()
    {
        return this.data == null ? null : this.surfaceBounds();
    }

    private ColorBounds surfaceBounds()
    {
        Vec3i size = this.data.size;

        return new ColorBounds(0D, 0D, 0D, size.getX(), size.getY(), size.getZ());
    }

    private void renderBlockEntities(PoseStack matrices, CustomVertexConsumerProvider consumers, int light, Color tint, float formOpacity, boolean inert, StructureColor effects, float tickDelta, StructureFilter filter)
    {
        EdgeAmount edges = this.shownBevel == null ? null : EdgeAmount.of(this.shownBevel.whole(), this.shownBevel.segments(), matrices.last().pose());

        consumers.rounding(edges, () -> this.blockEntities.render(this.form, this.data, matrices, consumers, light, tint, formOpacity, inert, effects, tickDelta, filter));

        if (!inert && this.form.renderEntities.get())
        {
            this.decorEntities.render(this.data, matrices, consumers, light, tickDelta, filter);
        }
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.ensureData();

        if (this.data == null || this.data.isEmpty())
        {
            return;
        }

        Vec3i size = this.data.size;
        StructureFilter filter = StructureFilter.from(this.form, size.getX(), size.getY(), size.getZ());

        if (filter.isEmpty())
        {
            return;
        }

        StructureFilter meshFilter = this.ensureBaked(filter);

        context.batcher.getContext().flush();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack matrices = GuiMatrices.space(context.batcher.getContext());
        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        float maxDim = Math.max(size.getX(), Math.max(size.getY(), size.getZ()));
        float uiScale = maxDim > 0 ? (1.5F / maxDim) * this.form.uiScale.get() : this.form.uiScale.get();

        matrices.pushPose();

        try
        {
            MatrixStackUtils.multiply(matrices, uiMatrix);
            matrices.scale(uiScale, uiScale, uiScale);

            Vector3f offset = this.getOffset();

            matrices.translate(offset.x, offset.y, offset.z);
            matrices.last().normal().getScale(Vectors.EMPTY_3F);
            matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            Color set = this.form.color.get();
            int tint = set.getARGBColor();
            SoftClass opacity = SoftOpacityPolicy.classify(set.a);
            float tickDelta = context.getTransition();

            consumers.setUI(true);

            if (opacity == SoftClass.SOFT)
            {
                this.softDraw.draw(this.shown, null, matrices, LightTexture.FULL_BLOCK, tint, false,
                    () -> this.renderBlockEntities(matrices, consumers, LightTexture.FULL_BLOCK, set, set.a, true, null, tickDelta, filter),
                    new StructureColor(ColorPassPlan.EMPTY, ColorBounds.UNIT, null, set), null, meshFilter, SoftRange.ALL, true);
            }
            else if (opacity == SoftClass.OPAQUE)
            {
                this.shown.render(matrices.last(), consumers, LightTexture.FULL_BLOCK, tint, false, meshFilter);
                this.renderBlockEntities(matrices, consumers, LightTexture.FULL_BLOCK, set, set.a, true, null, tickDelta, filter);
                consumers.endBatch();
            }
        }
        finally
        {
            consumers.setUI(false);
            matrices.popPose();
        }
    }

    private boolean shellsShow(float formOpacity, float bodyOpacity)
    {
        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(this.form);

        if (shells == null || shells.isEmpty())
        {
            return false;
        }

        for (ColorElementPlans.Group group : ColorElementPlans.of(VanillaFormColorPass.wholePlanOf(this.form), null, shells, formOpacity, bodyOpacity, null).groups())
        {
            if (SoftOpacityPolicy.classify(group.opacity()) != SoftClass.HIDDEN)
            {
                return true;
            }
        }

        return false;
    }

    private boolean deferSoft(FormRenderingContext context, Color tintColor, float formOpacity, int light, int tint, StructureColor color, float tickDelta, StructureFilter meshFilter, StructureFilter entityFilter)
    {
        PoseStack drawStack = SoftFlatDraw.copyOf(context.stack);
        Vec3i size = this.data.size;
        BakedStructure baked = this.shown;
        BakedStructure sharp = this.baked;
        Runnable entities = () ->
        {
            this.outlineHull.draw(this.form, sharp, this.surfaceBounds(), drawStack, tintColor.a, formOpacity, light, false, false);
            this.renderBlockEntities(drawStack, FormUtilsClient.getProvider(), light, tintColor, formOpacity, false, color, tickDelta, entityFilter);
        };
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Runnable trace = () -> baked.trace(drawStack.last(), consumers);
        Vector3f box = new Vector3f(size.getX(), size.getY(), size.getZ());
        /* The effects of the colour are passes of all the blocks, so with them they stay together */
        Supplier<SoftSlices> slices = () -> SoftSlices.ofBox(this.form, new Matrix4f(RenderSystem.getModelViewMatrix()).mul(SoftFlatDraw.seen(drawStack, new Vector3f(box).mul(0.5F))), box, color.active());
        BiConsumer<SoftRange, Boolean> flat = (range, closes) -> VanillaFormColorPass.forcingNativePrograms(() -> this.softDraw.draw(baked, null, drawStack, light, tint, true,
            () -> this.outlineHull.draw(this.form, sharp, this.surfaceBounds(), drawStack, tintColor.a, formOpacity, light, false, false), color, null, meshFilter, range, closes));
        BiConsumer<SoftRange, Boolean> draw = (range, closes) -> this.softDraw.draw(baked, this.gpuBuffer, drawStack, light, tint, false, entities, color,
            this.glintOf(drawStack, baked, tintColor, light, tint, meshFilter), meshFilter, range, closes);

        if (SoftFlatDraw.tryDeferSlicesPostComposite(tintColor.a, this.form.noshadingOpacity.get(), context.ui, false, slices, (range) -> flat.accept(range, false), () -> flat.accept(null, true)))
        {
            consumers.foresee(trace);
            this.renderBlockEntities(context.stack, consumers, light, tintColor, formOpacity, false, color, tickDelta, entityFilter);
            consumers.endBatch();

            return true;
        }

        boolean deferred = SoftFlatDraw.tryDeferSlices(tintColor.a, context.ui, false, slices, (range) -> draw.accept(range, false), () -> draw.accept(null, true));

        if (deferred)
        {
            consumers.foresee(trace);
        }

        return deferred;
    }

    @Override
    public int faceCount()
    {
        this.ensureData();

        if (this.data == null || this.data.isEmpty())
        {
            return 0;
        }

        Vec3i size = this.data.size;
        StructureFilter filter = StructureFilter.from(this.form, size.getX(), size.getY(), size.getZ());

        if (filter.isEmpty())
        {
            return 0;
        }

        this.ensureBaked(filter);

        return this.baked.quadCount();
    }

    @Override
    public int averageColor()
    {
        this.ensureData();

        if (this.data == null)
        {
            return -1;
        }

        if (this.averagedData != this.data)
        {
            Map<BlockState, Integer> blocks = new HashMap<>();

            this.data.getBlocks().values().forEach((state) -> blocks.merge(state, 1, Integer::sum));
            this.average = AverageColors.blocks(blocks);
            this.averagedData = this.data;
        }

        return AverageColors.tinted(this.average, this.form.color.get().getRGBColor());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        /* It is measured before its first draw, and one without a size would be taken for something small */
        this.ensureData();

        if (this.data != null)
        {
            DrawnParts.add(out, bone, this.surfaceBounds(), new Matrix4f(root).translate(this.getOffset()), this.getMatter());
        }
    }

    private StructureMatter getMatter()
    {
        Vec3i size = this.data.size;
        StructureFilter filter = StructureFilter.from(this.form, size.getX(), size.getY(), size.getZ());
        boolean fluids = this.form.renderFluid.get();

        if (this.matter == null || !this.matter.isOf(this.data, this.world, filter, fluids))
        {
            this.matter = new StructureMatter(this.data, this.world, filter, fluids, () -> this.form.color.get().getRGBColor());
        }

        return this.matter;
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        this.ensureData();

        if (this.data == null || this.data.isEmpty())
        {
            return;
        }

        Vec3i size = this.data.size;
        StructureFilter filter = StructureFilter.from(this.form, size.getX(), size.getY(), size.getZ());

        if (filter.isEmpty())
        {
            return;
        }

        StructureFilter meshFilter = this.ensureBaked(filter);

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        int light = context.light;

        if (this.form.emitLight.get())
        {
            int blockLight = Math.max(0, Math.min(15, this.form.lightIntensity.get()));
            light = (light & 0xFFFF0000) | (blockLight << 4);
        }

        boolean isPicking = context.isPicking();
        float tickDelta = context.getTransition();
        Vector3f offset = this.getOffset();

        context.stack.pushPose();

        try
        {
            context.stack.translate(offset.x, offset.y, offset.z);

            if (isPicking)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(context, BBSPrograms.getPickerModelsProgram());
                    Programs.use(BBSPrograms::getPickerModelsProgram);
                });

                light = 0;
            }

            Color tintColor = new Color().set(context.color);
            tintColor.mul(this.form.color.get());

            ColorPassPlan formPlan = isPicking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);
            float formOpacity = tintColor.a;

            tintColor.a = formPlan.alphaOfForm(tintColor.a);

            ColorBounds bounds = this.surfaceBounds();
            ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, bounds);
            PoseStack colorRoot = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);
            StructureColor color = new StructureColor(colorPlan, bounds, colorRoot, tintColor);
            int tint = tintColor.getARGBColor();

            if (!isPicking)
            {
                this.outlineHull.capture(this.form, this.baked, context.stack);
            }

            boolean bodyHidden = !isPicking && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(tintColor.a) == SoftClass.HIDDEN;

            if (bodyHidden && !this.shellsShow(formOpacity, tintColor.a))
            {
                return;
            }

            if (bodyHidden)
            {
                this.outlineHull.draw(this.form, this.baked, bounds, context.stack, tintColor.a, formOpacity, light, true, false);
                consumers.endBatch();

                return;
            }

            if (!isPicking && this.deferSoft(context, tintColor, formOpacity, light, tint, color, tickDelta, meshFilter, filter))
            {
                return;
            }

            PackColorPasses.run(colorPlan, bounds, color.root(), tintColor, light,
                (shade, illumination, hook) -> this.drawBlocks(shade, illumination, null, hook, context.stack, consumers, isPicking, color.active(), meshFilter),
                (effect, shade, illumination) -> this.drawBlocks(shade, illumination, effect, null, context.stack, consumers, isPicking, color.active(), meshFilter));

            if (isPicking && OutlineBodyMask.drawing())
            {
                this.outlineHull.drawIntoMask(this.form, this.baked, context.stack);
            }

            this.outlineHull.draw(this.form, this.baked, bounds, context.stack, tintColor.a, formOpacity, light, true, isPicking);
            this.renderGlint(this.shown, context.stack, consumers, isPicking ? null : GlintModifierPlans.bodyTableOf(this.form), tintColor.a, light, tint, meshFilter);
            this.renderBlockEntities(context.stack, consumers, light, tintColor, formOpacity, isPicking, isPicking ? null : color, tickDelta, filter);
            consumers.endBatch();
        }
        finally
        {
            if (isPicking)
            {
                CustomVertexConsumerProvider.clearRunnables();
            }

            context.stack.popPose();
            GlState.enableDepthTest();
        }
    }
}
