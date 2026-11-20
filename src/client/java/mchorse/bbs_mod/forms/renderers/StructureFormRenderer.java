package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.forms.structure.StructureSoftDraw;
import mchorse.bbs_mod.forms.structure.StructureWorld;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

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
    private Level structureWorld;

    private final Vector3f offset = new Vector3f();
    private final StructureSoftDraw softDraw = new StructureSoftDraw();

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

    /** Includes the complete template, using the same centering as the world draw. */
    public boolean collectBounds(Matrix4f matrix, Consumer<Vector3fc> consumer)
    {
        this.ensureData();
        if (this.data == null || this.data.isEmpty())
        {
            return false;
        }

        Vector3f origin = this.getOffset();
        Vec3i size = this.data.size;
        for (int corner = 0; corner < 8; corner++)
        {
            consumer.accept(new Vector3f(
                origin.x + ((corner & 1) == 0 ? 0F : size.getX()),
                origin.y + ((corner & 2) == 0 ? 0F : size.getY()),
                origin.z + ((corner & 4) == 0 ? 0F : size.getZ())).mulPosition(matrix));
        }
        return true;
    }

    private void ensureBaked()
    {
        if (this.baked == null || !this.baked.isValidFor(this.world))
        {
            this.baked = BakedStructure.bake(this.data, this.world, this.form.renderFluid.get());
        }
    }

    private void renderBlockEntities(PoseStack matrices, CustomVertexConsumerProvider consumers, int light, int overlay, Color tint)
    {
        if (blockEntityDepth >= 2 || this.data == null)
        {
            return;
        }

        blockEntityDepth += 1;

        try
        {
            this.doRenderBlockEntities(matrices, consumers, light, overlay, tint);
        }
        finally
        {
            blockEntityDepth -= 1;
        }
    }

    private void doRenderBlockEntities(PoseStack matrices, CustomVertexConsumerProvider consumers, int light, int overlay, Color tint)
    {
        if (this.blockEntities == null)
        {
            Level client = Minecraft.getInstance().level;

            if (client == null)
            {
                return;
            }

            this.blockEntities = new ArrayList<>();
            this.erroredBlockEntities.clear();

            Map<BlockPos, BlockEntity> byPos = new HashMap<>();

            for (Map.Entry<BlockPos, CompoundTag> e : this.data.getBlockEntities().entrySet())
            {
                try
                {
                    BlockEntity blockEntity = BlockEntity.loadStatic(
                        e.getKey(),
                        this.data.getBlockState(e.getKey()),
                        e.getValue(),
                        client.registryAccess()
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

        Level targetWorld = this.structureWorld != null ? this.structureWorld : Minecraft.getInstance().level;
        BlockEntityRenderDispatcher dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();

        if (this.form.tintBlockEntities.get() && tint != null)
        {
            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
        }

        FormRenderCommands.get().render(queue ->
        {
            for (BlockEntity blockEntity : this.blockEntities)
            {
                BlockPos pos = blockEntity.getBlockPos();

                if (this.erroredBlockEntities.contains(pos))
                {
                    continue;
                }

                if (targetWorld != null)
                {
                    blockEntity.setLevel(targetWorld);
                }

                matrices.pushPose();
                matrices.translate(pos.getX(), pos.getY(), pos.getZ());

                try
                {
                    BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, 0F, null, false);

                    if (state != null)
                    {
                        dispatcher.submit(state, matrices, queue, new CameraRenderState());
                    }
                }
                catch (Exception ex)
                {
                    this.erroredBlockEntities.add(pos);
                }

                matrices.popPose();
            }
        });

        if (this.form.tintBlockEntities.get() && tint != null)
        {
            consumers.setSubstitute(null);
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

        this.ensureBaked();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack matrices = new PoseStack();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        Vec3i size = this.data.size;
        float maxDim = Math.max(size.getX(), Math.max(size.getY(), size.getZ()));
        float uiScale = maxDim > 0 ? (1.5F / maxDim) * this.form.uiScale.get() : this.form.uiScale.get();

        matrices.pushPose();
        MatrixStackUtils.multiply(matrices, uiMatrix);
        matrices.scale(uiScale, uiScale, uiScale);

        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), matrices, false);
        Vector3f offset = this.getOffset();
        matrices.translate(offset.x, offset.y, offset.z);

        matrices.last().normal().getScale(Vectors.EMPTY_3F);
        matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();
        int tint = set.getARGBColor();

        /* The preview has no world render to flush a queue, so a soft structure is drawn right here the way the
         * queue would (blocks back to front, then the depth stamp); a fully transparent one is not drawn at all. */
        SoftClass opacity = SoftOpacityPolicy.classify(set.a);

        consumers.setUI(true);

        colors.run(() ->
        {
            if (opacity == SoftClass.SOFT)
            {
                this.softDraw.draw(this.baked, matrices, LightTexture.FULL_BLOCK, tint, false,
                    () -> this.renderBlockEntities(matrices, consumers, LightTexture.FULL_BLOCK, OverlayTexture.NO_OVERLAY, set));
            }
            else if (opacity == SoftClass.OPAQUE)
            {
                this.baked.render(matrices.last(), consumers, LightTexture.FULL_BLOCK, tint);
                this.renderBlockEntities(matrices, consumers, LightTexture.FULL_BLOCK, OverlayTexture.NO_OVERLAY, set);
                consumers.endBatch();
            }
        });

        consumers.setUI(false);

        matrices.popPose();
    }

    /**
     * A soft structure is drawn later, block by block back to front, so it neither hides its own blocks
     * nor the forms behind it. Sorted by the center of the structure as a whole.
     *
     * @return {@code true} if the draw was queued
     */
    private boolean deferSoft(FormRenderingContext context, Color tintColor, int light, int tint, FormColorDraw colors)
    {
        PoseStack drawStack = SoftFlatDraw.copyOf(context.stack);
        Vec3i size = this.data.size;
        BakedStructure baked = this.baked;
        int overlay = OverlayTexture.NO_OVERLAY;
        Runnable blockEntities = () -> this.renderBlockEntities(drawStack, FormUtilsClient.getProvider(), light, overlay, tintColor);
        DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, size.getX() / 2F, size.getY() / 2F, size.getZ() / 2F);

        /* With No shading the blocks are drawn after the shader pack composed the frame, whatever the opacity.
         * The block entities keep their own render layers (other vertex formats than the BBS model shader), so
         * they stay on the live path, lit by the pack. */
        if (SoftFlatDraw.tryDeferPostComposite(tintColor.a, this.form.noshadingOpacity.get(), context.ui, false, false, true, distance,
            () -> colors.run(() -> this.softDraw.draw(baked, drawStack, light, tint, true, () -> {}))))
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            this.renderBlockEntities(context.stack, consumers, light, overlay, tintColor);
            consumers.endBatch();

            return true;
        }

        return SoftFlatDraw.tryDefer(tintColor.a, context.ui, false, false, distance, () -> colors.run(() -> this.softDraw.draw(baked, drawStack, light, tint, false, blockEntities)));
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

        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), context.stack, context.isPicking());
        context.stack.pushPose();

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
                });

                light = 0;
            }

            Color set = this.form.color.get();
            Color tintColor = new Color().set(context.color);
            tintColor.mul(set);

            int tint = tintColor.getARGBColor();

            /* A fully transparent structure is not drawn: the solid layers do not blend, so their alpha is ignored and
             * the blocks would show opaque (2.2 skips it too; picking and the shadow pass still draw it). */
            if (!isPicking && !BBSRendering.isIrisShadowPass() && SoftOpacityPolicy.classify(tintColor.a) == SoftClass.HIDDEN)
            {
                context.stack.popPose();
                GlStateManager._enableDepthTest();

                return;
            }

            if (!isPicking && this.deferSoft(context, tintColor, light, tint, colors))
            {
                context.stack.popPose();
                GlStateManager._enableDepthTest();

                return;
            }

            this.baked.render(context.stack.last(), consumers, light, tint, isPicking);
            this.renderBlockEntities(context.stack, consumers, light, OverlayTexture.NO_OVERLAY, tintColor);

            consumers.endBatch();
        }
        finally
        {
            if (context.isPicking())
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
        }

        context.stack.popPose();

        GlStateManager._enableDepthTest();
    }
}
