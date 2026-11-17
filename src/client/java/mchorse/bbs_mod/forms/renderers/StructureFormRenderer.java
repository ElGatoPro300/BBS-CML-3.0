package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineStructureHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineStructureNotices;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureColor;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.forms.structure.StructureSoftDraw;
import mchorse.bbs_mod.forms.structure.StructureWorld;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * StructureFormRenderer
 *
 * FormRenderer orchestrator for StructureForm: replays baked structure buffers
 * and renders block entities with proper lighting, ARGB tinting, and picking shader support.
 */
public class StructureFormRenderer extends FormRenderer<StructureForm>
{
    private static int blockEntityDepth;

    private String lastStructure;
    private String lastBiome;
    private int lastGeneration = -1;
    private boolean lastRenderFluid;

    private StructureRenderData data;
    private StructureRenderWorld world;
    private BakedStructure baked;

    private List<BlockEntity> blockEntities;
    private final Set<BlockPos> erroredBlockEntities = new HashSet<>();
    private World structureWorld;

    private final Vector3f offset = new Vector3f();
    private final StructureSoftDraw softDraw = new StructureSoftDraw();
    private final OutlineStructureHull outlineHull = new OutlineStructureHull();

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

        if (generation != this.lastGeneration || !Objects.equals(structure, this.lastStructure))
        {
            this.lastGeneration = generation;
            this.lastStructure = structure;
            this.reset();
        }

        if (this.data == null)
        {
            this.data = StructureManager.get(structure);

            if (this.data == null)
            {
                return;
            }
        }

        if (this.world == null || !Objects.equals(biome, this.lastBiome) || renderFluid != this.lastRenderFluid)
        {
            this.lastBiome = biome;
            this.lastRenderFluid = renderFluid;
            this.world = new StructureRenderWorld(this.data, biome);
            this.baked = null;
        }
    }

    private void reset()
    {
        this.data = null;
        this.world = null;
        this.baked = null;
        this.outlineHull.delete();
        this.blockEntities = null;
        this.structureWorld = null;
        this.erroredBlockEntities.clear();
    }

    private Vector3f getOffset()
    {
        if (this.data == null)
        {
            return this.offset.set(0F, 0F, 0F);
        }

        Vec3i size = this.data.size;

        return this.offset.set(
            -size.getX() / 2F,
            0F,
            -size.getZ() / 2F
        );
    }

    private void ensureBaked()
    {
        if (this.baked == null || !this.baked.isValidFor(this.world))
        {
            this.baked = BakedStructure.bake(this.data, this.world, this.form.renderFluid.get());
        }
    }

    /** @return the draw of the glint for the replay of a soft structure, or {@code null} when the form has none (the replay then makes no depth for it) */
    private Runnable glintOf(MatrixStack stack, BakedStructure baked, Color tintColor, int light, int tint)
    {
        GlintTable table = GlintModifierPlans.bodyTableOf(this.form);

        return table == null || table.isEmpty() ? null : () -> this.renderGlint(baked, stack, FormUtilsClient.getProvider(), table, tintColor.a, light, tint);
    }

    /** The glint of the modifiers over the blocks: the structure drawn again as the glint layer alone (a style of the own program, or the layers of the game of a shader pack). */
    private void renderGlint(BakedStructure baked, MatrixStack stack, CustomVertexConsumerProvider consumers, GlintTable table, float opacity, int light, int tint)
    {
        GlintAtlasPass.render(table, opacity, stack, false, light, () ->
        {
            baked.render(stack.peek(), consumers, light, tint, false, true);
            consumers.draw();
        }, (program, style, glint, mask) ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> GlintAtlasPass.setup(program, style, glint, mask));

            try
            {
                baked.render(stack.peek(), consumers, light, tint, false, true);
                consumers.draw();
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
                GlintAtlasPass.finish();
            }
        });
    }

    /**
     * The luminous paints of the form with a shader pack: flat color over the blocks, drawn after the pack composed the frame with the programs of the mod (the pack would light a paint
     * again), with the depth of the scene, pulled a little toward the camera.
     *
     * @param blocks   whether the blocks get the paints (a draw that already painted them, the one with No shading, passes {@code false})
     * @param entities whether the block entities get them: the pack draws them live, so their paints are drawn here too
     */
    private void deferLuminous(BakedStructure baked, MatrixStack stack, Color tintColor, ColorPassPlan luminous, ColorBounds bounds, MatrixStack root, boolean blocks, boolean entities)
    {
        if (luminous.isEmpty() || root == null || this.data == null)
        {
            return;
        }

        MatrixStack drawStack = SoftFlatDraw.copyOf(stack);
        Color color = tintColor.copy();
        Vec3i size = this.data.size;

        SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack, size.getX() / 2F, size.getY() / 2F, size.getZ() / 2F), () -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            RenderSystem.polygonOffset(-1F, -1F);
            RenderSystem.enablePolygonOffset();

            try
            {
                /* Only the paints: the blocks themselves were drawn by the pack */
                ModelSurfaceColorPass.renderAddedPasses(luminous, bounds, root, VanillaFormColorPass.PLAIN, color, (program, shade, illumination) ->
                {
                    ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                    if (blocks)
                    {
                        if (effect != null)
                        {
                            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                            {
                                /* The layer of a solid or cutout block turns the blend off when it starts: the redraw of a glow adds, and a darkening one multiplies, over what is there, so it is on (the block form does the same) */
                                RenderSystem.enableBlend();
                                RenderSystem.setShader(() -> effect);
                            });
                        }

                        baked.render(drawStack.peek(), consumers, illumination, shade.getARGBColor(), false, true);
                        consumers.draw();

                        if (effect != null)
                        {
                            CustomVertexConsumerProvider.clearRunnables();
                        }
                    }

                    if (entities && effect != null)
                    {
                        this.paintBlockEntities(drawStack, consumers, shade, effect);
                    }
                });
            }
            finally
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
            }
        }));
    }

    /**
     * The block entities drawn once with the program of a paint and its color. Only the layers that have the format of that program take it: a layer of text, of a beam or of lines
     * keeps its own program and its color, as in the passes of the effects. No outline scope is open, so nothing is collected.
     */
    private void paintBlockEntities(MatrixStack stack, CustomVertexConsumerProvider consumers, Color shade, ShaderProgram effect)
    {
        if (this.blockEntities == null || this.data == null || blockEntityDepth >= 2)
        {
            return;
        }

        World targetWorld = this.structureWorld != null ? this.structureWorld : MinecraftClient.getInstance().world;

        blockEntityDepth += 1;
        consumers.setSubstitute(BBSRendering.getColorConsumer(shade));
        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            if (layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL)
            {
                RenderSystem.enableBlend();
                RenderSystem.setShader(() -> effect);
            }
        });

        try
        {
            this.drawBlockEntities(stack, consumers, targetWorld, MinecraftClient.getInstance().getBlockEntityRenderDispatcher(), null, Integer.MAX_VALUE, LightmapTextureManager.MAX_LIGHT_COORDINATE, false);
        }
        finally
        {
            consumers.draw();
            CustomVertexConsumerProvider.clearRunnables();
            consumers.setSubstitute(null);
            blockEntityDepth -= 1;
        }
    }

    /** The blocks of the structure drawn once, with the program an effect chose ({@code effect}), or with the layers of the pack and the pass {@code hook} puts its effects into. */
    private void drawBlocks(Color shade, int illumination, ShaderProgram effect, Consumer<RenderLayer> hook, MatrixStack stack, CustomVertexConsumerProvider consumers, boolean picking, boolean active)
    {
        if (effect != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                /* The layer of a solid or cutout block turns the blend off when it starts: the redraw of a glow adds, and a darkening one multiplies, over what is there, so it is on (the block form does the same) */
                RenderSystem.enableBlend();
                RenderSystem.setShader(() -> effect);
            });
        }
        else if (hook != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat(hook);
        }

        /* The blocks of the mesh carry the shade of their faces in their vertex colors (the layers of the terrain take it as it is); the model program of the effects would shade them again by the
         * normal and the structure came out darker as soon as an effect was in the plan, even with none showing */
        GlUniform diffuse = effect == null ? null : effect.getUniform("NoDiffuse");

        if (diffuse != null)
        {
            diffuse.set(1F);
        }

        try
        {
            this.baked.render(stack.peek(), consumers, illumination, shade.getARGBColor(), picking, active);
            consumers.draw();
        }
        finally
        {
            if (diffuse != null)
            {
                diffuse.set(0F);
            }
        }

        if (effect != null || hook != null)
        {
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    /** @return the box of the structure, in its own space */
    private ColorBounds surfaceBounds()
    {
        Vec3i size = this.data.size;

        return new ColorBounds(0D, 0D, 0D, size.getX(), size.getY(), size.getZ());
    }

    private void renderBlockEntities(MatrixStack matrices, CustomVertexConsumerProvider consumers, int light, int overlay, Color tint, float formOpacity, boolean inert, StructureColor effects)
    {
        if (blockEntityDepth >= 2 || this.data == null)
        {
            return;
        }

        blockEntityDepth += 1;

        try
        {
            this.doRenderBlockEntities(matrices, consumers, light, overlay, tint, formOpacity, inert, effects);
        }
        finally
        {
            blockEntityDepth -= 1;
        }
    }

    private void doRenderBlockEntities(MatrixStack matrices, CustomVertexConsumerProvider consumers, int light, int overlay, Color tint, float formOpacity, boolean inert, StructureColor effects)
    {
        if (this.blockEntities == null)
        {
            World client = MinecraftClient.getInstance().world;

            if (client == null)
            {
                return;
            }

            this.blockEntities = new ArrayList<>();
            this.erroredBlockEntities.clear();

            Map<BlockPos, BlockEntity> byPos = new HashMap<>();

            for (Map.Entry<BlockPos, NbtCompound> e : this.data.getBlockEntities().entrySet())
            {
                try
                {
                    BlockEntity blockEntity = BlockEntity.createFromNbt(
                        e.getKey(),
                        this.data.getBlockState(e.getKey()),
                        e.getValue(),
                        client.getRegistryManager()
                    );

                    if (blockEntity != null)
                    {
                        this.blockEntities.add(blockEntity);
                        byPos.put(e.getKey(), blockEntity);
                    }
                }
                catch (Exception ex)
                {
                    this.erroredBlockEntities.add(e.getKey());
                }
            }

            this.structureWorld = StructureWorld.create(this.data, byPos);
        }

        World targetWorld = this.structureWorld != null ? this.structureWorld : MinecraftClient.getInstance().world;
        BlockEntityRenderDispatcher dispatcher = MinecraftClient.getInstance().getBlockEntityRenderDispatcher();

        /* The Outline (Geometry): the cuboids the renderers of the block entities draw are collected as a mob's are (with the pose of each one: a lid that opens), and their shells are
         * drawn when all of them are drawn; the preview, picking and the shadow map are inert */
        Vec3i size = this.data.size;
        ColorBounds structureBox = new ColorBounds(0D, 0D, 0D, size.getX(), size.getY(), size.getZ());

        /* The silhouette of a group of forms is being made: the cuboids the block entities draw go into it as they are (the picking draw of the game renderers does not reach the mask with a pack) */
        OutlineMobShells.Scope shells = inert && OutlineBodyMask.drawing() ? OutlineMobShells.beginMask(this.form, matrices, light, structureBox)
            : OutlineMobShells.begin(this.form, inert, tint == null ? 1F : formOpacity, matrices, light, inert ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form),
                structureBox, inert ? null : GlintModifierPlans.tableOf(this.form));

        int max = BBSSettings.outlineStructureBlockEntities.get();
        int[] drawn = {0};
        boolean tinted = this.form.tintBlockEntities.get() && tint != null;
        Color base = tint == null ? Color.white() : tint;

        /* One pass of the block entities: the colors of the effect (or the tint of the form), and the program an effect chose or the hook of a pass of a shader pack */
        BlockEntityPass pass = (shade, effect, hook) ->
        {
            boolean own = shade != base && (shade.r != base.r || shade.g != base.g || shade.b != base.b || shade.a != base.a);

            if (tinted || own)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(shade));
            }

            if (effect != null)
            {
                /* Only the layers that have the format of the program of the effects take it: a layer of text, of a beam or of lines keeps its own (and has no effect) */
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL)
                    {
                        RenderSystem.enableBlend();
                        RenderSystem.setShader(() -> effect);
                    }
                });
            }
            else if (hook != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat(hook);
            }

            try
            {
                drawn[0] = this.drawBlockEntities(matrices, consumers, targetWorld, dispatcher, shells, max, light, inert);
            }
            finally
            {
                if (effect != null || hook != null)
                {
                    consumers.draw();
                    CustomVertexConsumerProvider.clearRunnables();
                }

                if (tinted || own)
                {
                    consumers.setSubstitute(null);
                }
            }
        };

        /* The color effects of the form on the block entities, as on its blocks: through the layers of the pack, or with the program of the mod without one */
        if (effects != null && effects.active() && !inert)
        {
            PackColorPasses.run(effects.plan(), effects.bounds(), effects.root(), base, light, (shade, illumination, hook) -> pass.run(shade, null, hook), (effect, shade, illumination) -> pass.run(shade, effect, null));
        }
        else
        {
            pass.run(base, null, null);
        }

        int index = drawn[0];

        if (shells.hasLayers())
        {
            OutlineStructureNotices.blockEntitiesOver(this.form, index > max ? max : -1);
        }

        /* The shells come after what the renderers drew, which waits in the provider until it is flushed */
        if (shells.hasCuboids())
        {
            consumers.draw();
        }

        shells.close();
    }

    /** One pass of the block entities of the structure. */
    @FunctionalInterface
    private interface BlockEntityPass
    {
        void run(Color shade, ShaderProgram effect, Consumer<RenderLayer> hook);
    }

    /**
     * Draws the block entities once with the dispatcher; the ones past the limit of the outline are drawn inside a scope that collects nothing, so they have no outline.
     *
     * @return the number of block entities drawn
     */
    private int drawBlockEntities(MatrixStack matrices, CustomVertexConsumerProvider consumers, World targetWorld, BlockEntityRenderDispatcher dispatcher, OutlineMobShells.Scope shells, int max, int light, boolean inert)
    {
        int index = 0;
        OutlineMobShells.Scope skipped = null;

        for (BlockEntity blockEntity : this.blockEntities)
        {
            BlockPos pos = blockEntity.getPos();

            if (this.erroredBlockEntities.contains(pos))
            {
                continue;
            }

            /* Past the limit the block entities are drawn with a scope that collects nothing, so they have no outline */
            if (index == max && shells.hasLayers())
            {
                skipped = OutlineMobShells.begin(this.form, true, 1F, matrices, light, ColorPassPlan.EMPTY, ColorBounds.UNIT, null);
            }

            index += 1;

            if (targetWorld != null)
            {
                blockEntity.setWorld(targetWorld);
            }

            matrices.push();
            matrices.translate(pos.getX(), pos.getY(), pos.getZ());

            try
            {
                dispatcher.render(blockEntity, 0F, matrices, consumers);
            }
            catch (Exception ex)
            {
                this.erroredBlockEntities.add(pos);
            }

            matrices.pop();
        }

        if (skipped != null)
        {
            skipped.close();
        }

        return index;
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.ensureData();

        if (this.data == null || this.data.isEmpty())
        {
            return;
        }

        this.ensureBaked();

        context.batcher.getContext().draw();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack matrices = context.batcher.getContext().getMatrices();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        Vec3i size = this.data.size;
        float maxDim = Math.max(size.getX(), Math.max(size.getY(), size.getZ()));
        float uiScale = maxDim > 0 ? (1.5F / maxDim) * this.form.uiScale.get() : this.form.uiScale.get();

        matrices.push();
        MatrixStackUtils.multiply(matrices, uiMatrix);
        matrices.scale(uiScale, uiScale, uiScale);

        Vector3f offset = this.getOffset();
        matrices.translate(offset.x, offset.y, offset.z);

        matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
        matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();
        int tint = set.getARGBColor();

        /* The preview has no world render to flush a queue, so a soft structure is drawn right here the way the
         * queue would (blocks back to front, then the depth stamp); a fully transparent one is not drawn at all. */
        SoftClass opacity = SoftOpacityPolicy.classify(set.a);

        consumers.setUI(true);

        if (opacity == SoftClass.SOFT)
        {
            this.softDraw.draw(this.baked, matrices, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, tint, false,
                () -> this.renderBlockEntities(matrices, consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, set, set.a, true, null));
        }
        else if (opacity == SoftClass.OPAQUE)
        {
            this.baked.render(matrices.peek(), consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, tint);
            this.renderBlockEntities(matrices, consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, set, set.a, true, null);
            consumers.draw();
        }

        consumers.setUI(false);

        matrices.pop();
    }

    /** @return whether a group of shells of the outline has an opacity while the blocks have none: the form still draws its hull */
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

    /**
     * A soft structure is drawn later, block by block back to front, so it neither hides its own blocks
     * nor the forms behind it. Sorted by the center of the structure as a whole.
     *
     * @return {@code true} if the draw was queued
     */
    private boolean deferSoft(FormRenderingContext context, Color tintColor, float formOpacity, int light, int tint, StructureColor color, ColorPassPlan luminous)
    {
        MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);
        Vec3i size = this.data.size;
        BakedStructure baked = this.baked;
        int overlay = OverlayTexture.DEFAULT_UV;
        Runnable blockEntities = () ->
        {
            this.outlineHull.draw(this.form, baked, this.surfaceBounds(), drawStack, tintColor.a, formOpacity, light, false, false);
            this.deferLuminous(baked, drawStack, tintColor, luminous, color.bounds(), color.root(), true, true);
            this.renderBlockEntities(drawStack, FormUtilsClient.getProvider(), light, overlay, tintColor, formOpacity, false, color);
        };
        DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, size.getX() / 2F, size.getY() / 2F, size.getZ() / 2F);

        /* With No shading the blocks are drawn after the shader pack composed the frame, whatever the opacity.
         * The block entities keep their own render layers (other vertex formats than the BBS model shader), so
         * they stay on the live path, lit by the pack. */
        if (SoftFlatDraw.tryDeferPostComposite(tintColor.a, this.form.noshadingOpacity.get(), context.ui, false, false, true, distance,
            () -> VanillaFormColorPass.forcingNativePrograms(() -> this.softDraw.draw(baked, drawStack, light, tint, true, () -> this.outlineHull.draw(this.form, baked, this.surfaceBounds(), drawStack, tintColor.a, formOpacity, light, false, false), color))))
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            this.renderBlockEntities(context.stack, consumers, light, overlay, tintColor, formOpacity, false, color);
            consumers.draw();
            /* The blocks were painted by this draw (the native programs have every effect); the block entities, drawn live by the pack, get their paints after the frame */
            this.deferLuminous(baked, drawStack, tintColor, luminous, color.bounds(), color.root(), false, true);

            return true;
        }

        return SoftFlatDraw.tryDefer(tintColor.a, context.ui, false, false, distance, () -> this.softDraw.draw(baked, drawStack, light, tint, false, blockEntities, color, this.glintOf(drawStack, baked, tintColor, light, tint)));
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        this.ensureData();

        if (this.data == null || this.data.isEmpty())
        {
            return;
        }

        this.ensureBaked();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        int light = context.light;

        if (this.form.emitLight.get())
        {
            int blockLight = Math.max(0, Math.min(15, this.form.lightIntensity.get()));
            light = (light & 0xFFFF0000) | (blockLight << 4);
        }

        context.stack.push();

        Vector3f offset = this.getOffset();
        context.stack.translate(offset.x, offset.y, offset.z);

        try
        {
            boolean isPicking = context.isPicking();

            if (isPicking)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(context, BBSShaders.getPickerModelsProgram());
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });

                light = 0;
            }

            Color set = this.form.color.get();
            Color tintColor = new Color().set(context.color);
            tintColor.mul(set);

            /* The colour modifiers: the opacity goes to the tint, the effects are drawn as passes of the blocks */
            ColorPassPlan formPlan = isPicking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);
            /* The blocks take the effects that reach the render layer 0; the outline takes the ones that reach it */
            float formOpacity = tintColor.a;

            tintColor.a = formPlan.alphaOfForm(tintColor.a);

            Vec3i size = this.data.size;
            ColorBounds bounds = new ColorBounds(0D, 0D, 0D, size.getX(), size.getY(), size.getZ());
            /* With a shader pack the effects go through the layers of the pack (see PackColorPasses), the luminous paints after the frame is composed (deferLuminous) */
            ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, bounds);
            ColorPassPlan luminous = VanillaFormColorPass.luminousAfterPack(formPlan, bounds);
            MatrixStack colorRoot = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);
            StructureColor color = new StructureColor(colorPlan, bounds, colorRoot, tintColor);

            int tint = tintColor.getARGBColor();

            /* A fully transparent structure is not drawn: the solid layers do not blend, so their alpha is ignored and
             * the blocks would show opaque (2.2 skips it too; picking and the shadow pass still draw it). */
            /* The hull in the contour of a Visual outline, now: a queued draw is replayed after the scope of the outline closed */
            if (!isPicking)
            {
                this.outlineHull.capture(this.form, this.baked, context.stack);
            }

            boolean bodyHidden = !isPicking && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(tintColor.a) == SoftClass.HIDDEN;

            /* Unless a group of shells has an opacity (a Color Alpha in another render layer): then the blocks are left out and the hull of the outline is drawn */
            if (bodyHidden && !this.shellsShow(formOpacity, tintColor.a))
            {
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            if (bodyHidden)
            {
                this.outlineHull.draw(this.form, this.baked, bounds, context.stack, tintColor.a, formOpacity, light, true, false);
                consumers.draw();
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            if (!isPicking && this.deferSoft(context, tintColor, formOpacity, light, tint, color, luminous))
            {
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            PackColorPasses.run(colorPlan, bounds, color.root(), tintColor, light,
                (shade, illumination, hook) -> this.drawBlocks(shade, illumination, null, hook, context.stack, consumers, isPicking, color.active()),
                (effect, shade, illumination) -> this.drawBlocks(shade, illumination, effect, null, context.stack, consumers, isPicking, color.active()));

            /* The Outline (Geometry): the hull of the surface of the structure, after its blocks */
            /* The silhouette of a group of forms is being made: the hull of the structure goes into it as it is */
            if (isPicking && OutlineBodyMask.drawing())
            {
                this.outlineHull.drawIntoMask(this.form, this.baked, context.stack);
            }

            this.outlineHull.draw(this.form, this.baked, bounds, context.stack, tintColor.a, formOpacity, light, true, isPicking);

            if (!isPicking)
            {
                this.deferLuminous(this.baked, context.stack, tintColor, luminous, bounds, colorRoot, true, true);
            }

            /* The glint of the modifier, over the blocks: the structure drawn again as the glint layer alone */
            this.renderGlint(this.baked, context.stack, consumers, isPicking ? null : GlintModifierPlans.bodyTableOf(this.form), tintColor.a, light, tint);

            this.renderBlockEntities(context.stack, consumers, light, OverlayTexture.DEFAULT_UV, tintColor, formOpacity, isPicking, isPicking ? null : color);

            consumers.draw();
        }
        finally
        {
            if (context.isPicking())
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
        }

        context.stack.pop();

        RenderSystem.enableDepthTest();
    }
}
