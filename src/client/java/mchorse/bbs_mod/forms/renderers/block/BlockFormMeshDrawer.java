package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.forms.structure.SodiumSpriteHook;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureWorld;
import mchorse.bbs_mod.mixin.client.ChestBlockEntityAccessor;
import mchorse.bbs_mod.mixin.client.ChestLidAnimatorAccessor;
import mchorse.bbs_mod.mixin.client.EnderChestBlockEntityAccessor;
import mchorse.bbs_mod.mixin.client.ShulkerBoxBlockEntityAccessor;
import mchorse.bbs_mod.utils.MathUtils;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.EnchantmentTableBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.FluidState;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Draws a {@link BlockForm} with biome tinting, optional fluids, breaking crack overlays,
 * and cached block entity rendering with animatable open progress.
 */
public class BlockFormMeshDrawer
{
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int MAX_REPEATED_BLOCK_ENTITIES = 128;
    /** Enough for one with a complicated model. */
    private static final int BLOCK_FACES = 64;

    private final SingleBlockRenderView view = new SingleBlockRenderView();
    private final BakedBlockGrid bakedGrid = new BakedBlockGrid();
    private final RandomSource random = RandomSource.create();
    private final Set<TextureAtlasSprite> cachedSprites = new HashSet<>();
    private final FluidEntityConsumer fluidConsumer = new FluidEntityConsumer();

    private BlockState spriteState;
    private BlockState entityState;
    private String entityNbt;
    private ClientLevel entityClientWorld;
    private BlockEntity blockEntity;
    private Level blockWorld;
    private boolean entityErrored;

    public void draw(
        BlockForm form,
        BlockState state,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay,
        float transition,
        boolean includeDamage
    )
    {
        if (state == null || state.isAir())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        BlockRenderDispatcher manager = mc.getBlockRenderer();

        this.view.configure(state, form.biome.get(), light);
        this.ensureSprites(manager, state);
        SodiumSpriteHook.markActive(this.cachedSprites);

        BlockGridLayout layout = BlockGridLayout.from(form);

        if (layout.isRepeated())
        {
            this.drawRepeated(form, state, layout, manager, matrices, consumers, light, overlay, transition, includeDamage);

            return;
        }

        RenderShape renderType = state.getRenderShape();

        if (renderType == RenderShape.MODEL)
        {
            BakedModel model = manager.getBlockModel(state);
            RenderType layer = ItemBlockRenderTypes.getRenderType(state, false);

            this.random.setSeed(42L);
            manager.getModelRenderer().tesselateBlock(this.view, model, state, BlockPos.ZERO, matrices, consumers.getBuffer(layer), false, this.random, 42L, overlay);
        }

        FluidState fluid = state.getFluidState();

        if (form.renderFluid.get() && !fluid.isEmpty())
        {
            PoseStack.Pose entry = matrices.last();

            this.fluidConsumer.configure(consumers.getBuffer(Sheets.translucentCullBlockSheet()), entry.pose(), entry.normal(), overlay);
            manager.renderLiquid(BlockPos.ZERO, this.view, this.fluidConsumer, state, fluid);
        }

        boolean drewBlockEntity = false;

        if (state.hasBlockEntity())
        {
            drewBlockEntity = this.renderBlockEntity(form, state, matrices, consumers, light, overlay, transition);
        }

        if (!drewBlockEntity && renderType == RenderShape.ENTITYBLOCK_ANIMATED)
        {
            manager.renderSingleBlock(state, matrices, consumers, light, overlay);
        }

        if (includeDamage && renderType == RenderShape.MODEL)
        {
            this.renderDamage(form, state, manager, matrices, consumers);
        }
    }

    /** @return how many faces the form is drawn with, more or less */
    public int faceCount(BlockForm form)
    {
        BlockGridLayout layout = BlockGridLayout.from(form);

        return layout.isRepeated() ? Math.max(BLOCK_FACES, this.bakedGrid.faceCount(form.blockState.get(), form.biome.get(), form.renderFluid.get(), layout)) : BLOCK_FACES;
    }

    private void drawRepeated(
        BlockForm form,
        BlockState state,
        BlockGridLayout layout,
        BlockRenderDispatcher manager,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay,
        float transition,
        boolean includeDamage
    )
    {
        RenderShape renderType = state.getRenderShape();

        matrices.pushPose();

        try
        {
            matrices.translate(layout.originOffsetX(), layout.originOffsetY(), layout.originOffsetZ());

            if (renderType == RenderShape.MODEL || (form.renderFluid.get() && !state.getFluidState().isEmpty()))
            {
                this.bakedGrid.draw(state, form.biome.get(), form.renderFluid.get(), layout, matrices, consumers, light, overlay);
            }

            if (state.hasBlockEntity() || renderType == RenderShape.ENTITYBLOCK_ANIMATED)
            {
                this.drawRepeatedBlockEntities(form, state, layout, manager, matrices, consumers, light, overlay, transition);
            }

            if (includeDamage && renderType == RenderShape.MODEL && form.destroyStage.get() > 0F)
            {
                this.renderRepeatedDamage(form, state, layout, manager, matrices, consumers);
            }
        }
        finally
        {
            matrices.popPose();
        }
    }

    private void drawRepeatedBlockEntities(
        BlockForm form,
        BlockState state,
        BlockGridLayout layout,
        BlockRenderDispatcher manager,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay,
        float transition
    )
    {
        int drawn = 0;

        for (int y = 0; y < layout.repeatY && drawn < MAX_REPEATED_BLOCK_ENTITIES; y++)
        {
            for (int z = 0; z < layout.repeatZ && drawn < MAX_REPEATED_BLOCK_ENTITIES; z++)
            {
                for (int x = 0; x < layout.repeatX && drawn < MAX_REPEATED_BLOCK_ENTITIES; x++)
                {
                    if (!layout.isOccupied(x, y, z))
                    {
                        continue;
                    }

                    matrices.pushPose();
                    matrices.translate(layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));

                    boolean ok = state.hasBlockEntity() && this.renderBlockEntity(form, state, matrices, consumers, light, overlay, transition);

                    if (!ok && state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED)
                    {
                        manager.renderSingleBlock(state, matrices, consumers, light, overlay);
                    }

                    matrices.popPose();
                    drawn += 1;
                }
            }
        }
    }

    private void renderRepeatedDamage(
        BlockForm form,
        BlockState state,
        BlockGridLayout layout,
        BlockRenderDispatcher manager,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers
    )
    {
        int stage = MathUtils.clamp((int) Math.ceil(form.destroyStage.get()) - 1, 0, ModelBakery.DESTROY_TYPES.size() - 1);
        RenderType layer = ModelBakery.DESTROY_TYPES.get(stage);
        boolean skipInterior = layout.hasTouchingNeighbors() && !layout.hollow;
        int drawn = 0;

        for (int y = 0; y < layout.repeatY && drawn < MAX_REPEATED_BLOCK_ENTITIES; y++)
        {
            for (int z = 0; z < layout.repeatZ && drawn < MAX_REPEATED_BLOCK_ENTITIES; z++)
            {
                for (int x = 0; x < layout.repeatX && drawn < MAX_REPEATED_BLOCK_ENTITIES; x++)
                {
                    if (!layout.isOccupied(x, y, z) || (skipInterior && !layout.isShellCell(x, y, z)))
                    {
                        continue;
                    }

                    matrices.pushPose();
                    matrices.translate(layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));

                    VertexConsumer consumer = new SheetedDecalTextureGenerator(consumers.getBuffer(layer), matrices.last().pose(), matrices.last().normal(), 1F);

                    manager.renderBreakingTexture(state, BlockPos.ZERO, this.view, matrices, consumer);
                    matrices.popPose();
                    drawn += 1;
                }
            }
        }
    }

    private void renderDamage(BlockForm form, BlockState state, BlockRenderDispatcher manager, PoseStack matrices, CustomVertexConsumerProvider consumers)
    {
        float stageValue = form.destroyStage.get();

        if (stageValue <= 0F)
        {
            return;
        }

        int stage = MathUtils.clamp((int) Math.ceil(stageValue) - 1, 0, ModelBakery.DESTROY_TYPES.size() - 1);
        RenderType layer = ModelBakery.DESTROY_TYPES.get(stage);
        VertexConsumer consumer = new SheetedDecalTextureGenerator(consumers.getBuffer(layer), matrices.last().pose(), matrices.last().normal(), 1F);

        manager.renderBreakingTexture(state, BlockPos.ZERO, this.view, matrices, consumer);
    }

    private boolean renderBlockEntity(
        BlockForm form,
        BlockState state,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay,
        float transition
    )
    {
        this.ensureBlockEntity(state, form.blockEntityNbt.get());

        if (this.entityErrored || this.blockEntity == null)
        {
            return false;
        }

        BlockEntityRenderDispatcher dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
        BlockEntityRenderer<BlockEntity> renderer = dispatcher.getRenderer(this.blockEntity);

        if (renderer == null)
        {
            return false;
        }

        Level targetWorld = this.blockWorld != null ? this.blockWorld : Minecraft.getInstance().level;

        if (targetWorld != null)
        {
            this.blockEntity.setLevel(targetWorld);
        }

        this.applyOpenProgress(this.blockEntity, MathUtils.clamp(getOpenProgress(form), 0F, 1F));

        try
        {
            renderer.render(this.blockEntity, transition, matrices, consumers, light, overlay);

            return true;
        }
        catch (Exception ex)
        {
            this.entityErrored = true;

            return false;
        }
    }

    /** The half of a double chest that hangs from the other one opens with it. */
    private static float getOpenProgress(BlockForm form)
    {
        float progress = form.openProgress.get();
        BlockState state = form.blockState.get();

        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            && form.getParentForm() instanceof BlockForm other && other.blockState.get().is(state.getBlock()))
        {
            return Math.max(progress, other.openProgress.get());
        }

        return progress;
    }

    private void applyOpenProgress(BlockEntity entity, float progress)
    {
        if (entity instanceof ChestBlockEntity chest)
        {
            ChestLidController animator = ((ChestBlockEntityAccessor) chest).bbs$getLidAnimator();

            ((ChestLidAnimatorAccessor) animator).bbs$setProgress(progress);
            ((ChestLidAnimatorAccessor) animator).bbs$setLastProgress(progress);
        }
        else if (entity instanceof EnderChestBlockEntity enderChest)
        {
            ChestLidController animator = ((EnderChestBlockEntityAccessor) enderChest).bbs$getLidAnimator();

            ((ChestLidAnimatorAccessor) animator).bbs$setProgress(progress);
            ((ChestLidAnimatorAccessor) animator).bbs$setLastProgress(progress);
        }
        else if (entity instanceof ShulkerBoxBlockEntity shulker)
        {
            ((ShulkerBoxBlockEntityAccessor) shulker).bbs$setAnimationProgress(progress);
            ((ShulkerBoxBlockEntityAccessor) shulker).bbs$setPrevAnimationProgress(progress);
        }
        else if (entity instanceof EnchantmentTableBlockEntity table)
        {
            table.oOpen = progress;
            table.open = progress;
        }
    }

    private void ensureBlockEntity(BlockState state, String nbtText)
    {
        ClientLevel client = Minecraft.getInstance().level;

        if (client == null)
        {
            this.blockEntity = null;
            this.blockWorld = null;

            return;
        }

        if (this.entityClientWorld == client && Objects.equals(this.entityState, state) && Objects.equals(this.entityNbt, nbtText))
        {
            return;
        }

        this.entityClientWorld = client;
        this.entityState = state;
        this.entityNbt = nbtText;
        this.entityErrored = false;
        this.blockEntity = null;
        this.blockWorld = null;

        if (!(state.getBlock() instanceof EntityBlock provider))
        {
            return;
        }

        try
        {
            BlockEntity created = null;
            CompoundTag parsedNbt = null;

            if (nbtText != null && !nbtText.trim().isEmpty())
            {
                parsedNbt = TagParser.parseTag(nbtText.trim());
            }

            if (parsedNbt != null && parsedNbt.contains("id"))
            {
                created = BlockEntity.loadStatic(BlockPos.ZERO, state, parsedNbt);
            }

            if (created == null)
            {
                created = provider.newBlockEntity(BlockPos.ZERO, state);

                if (created != null && parsedNbt != null)
                {
                    created.load(parsedNbt);
                }
            }

            if (created != null)
            {
                this.blockEntity = created;

                Map<BlockPos, CompoundTag> entityMap = parsedNbt != null
                    ? Collections.singletonMap(BlockPos.ZERO, parsedNbt)
                    : Collections.emptyMap();
                StructureRenderData data = StructureRenderData.create(
                    "bbs:block_form",
                    new Vec3i(1, 1, 1),
                    Collections.singletonMap(BlockPos.ZERO, state),
                    entityMap
                );

                this.blockWorld = StructureWorld.create(data, Collections.singletonMap(BlockPos.ZERO, created));
            }
        }
        catch (Exception ex)
        {
            this.entityErrored = true;
        }
    }

    private void ensureSprites(BlockRenderDispatcher manager, BlockState state)
    {
        if (Objects.equals(this.spriteState, state))
        {
            return;
        }

        this.spriteState = state;
        this.cachedSprites.clear();

        if (state.getRenderShape() == RenderShape.MODEL)
        {
            BakedModel model = manager.getBlockModel(state);

            this.random.setSeed(42L);

            for (Direction direction : DIRECTIONS)
            {
                for (BakedQuad quad : model.getQuads(state, direction, this.random))
                {
                    this.cachedSprites.add(quad.getSprite());
                }
            }

            for (BakedQuad quad : model.getQuads(state, null, this.random))
            {
                this.cachedSprites.add(quad.getSprite());
            }
        }

        FluidState fluid = state.getFluidState();

        if (!fluid.isEmpty())
        {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getType());

            if (handler != null)
            {
                for (TextureAtlasSprite sprite : handler.getFluidSprites(this.view, BlockPos.ZERO, fluid))
                {
                    if (sprite != null)
                    {
                        this.cachedSprites.add(sprite);
                    }
                }
            }
        }
    }

    /**
     * Transforms fluid vertices by the active matrix stack and supplies the overlay element
     * required by entity-format render layers.
     */
    private static class FluidEntityConsumer implements VertexConsumer
    {
        private final Vector4f position = new Vector4f();
        private final Vector3f normal = new Vector3f();

        private VertexConsumer delegate;
        private Matrix4f positionMatrix;
        private Matrix3f normalMatrix;
        private int overlay;

        public void configure(VertexConsumer delegate, Matrix4f positionMatrix, Matrix3f normalMatrix, int overlay)
        {
            this.delegate = delegate;
            this.positionMatrix = positionMatrix;
            this.normalMatrix = normalMatrix;
            this.overlay = overlay;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z)
        {
            this.position.set((float) x, (float) y, (float) z, 1F);
            this.positionMatrix.transform(this.position);
            this.delegate.vertex(this.position.x, this.position.y, this.position.z);

            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            this.delegate.color(red, green, blue, alpha);

            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v)
        {
            this.delegate.uv(u, v);
            this.delegate.overlayCoords(this.overlay);

            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v)
        {
            this.delegate.overlayCoords(u, v);

            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v)
        {
            this.delegate.uv2(u, v);

            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            this.normal.set(x, y, z);
            this.normalMatrix.transform(this.normal);
            this.delegate.normal(this.normal.x, this.normal.y, this.normal.z);

            return this;
        }

        @Override
        public void endVertex()
        {
            this.delegate.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha)
        {
            this.delegate.defaultColor(red, green, blue, alpha);
        }

        @Override
        public void unsetDefaultColor()
        {
            this.delegate.unsetDefaultColor();
        }
    }
}
