package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.forms.structure.StructureWorld;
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

        Vector3f offset = this.getOffset();
        matrices.translate(offset.x, offset.y, offset.z);

        matrices.last().normal().getScale(Vectors.EMPTY_3F);
        matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();
        int tint = set.getARGBColor();

        consumers.setUI(true);
        this.baked.render(matrices.last(), consumers, LightTexture.FULL_BRIGHT, tint);
        this.renderBlockEntities(matrices, consumers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, set);
        consumers.endBatch();
        consumers.setUI(false);

        matrices.popPose();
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

            this.baked.render(context.stack.last(), consumers, light, tint, isPicking);
            this.renderBlockEntities(context.stack, consumers, light, context.overlay, tintColor);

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
