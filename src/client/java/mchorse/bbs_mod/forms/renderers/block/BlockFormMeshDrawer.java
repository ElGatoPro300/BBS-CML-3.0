package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.forms.structure.BakedStructure;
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

import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ChestLidAnimator;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BlockRenderLayers;
import net.minecraft.client.render.OverlayVertexConsumer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.render.model.ModelBaker;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.storage.NbtReadView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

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
    private final Random random = Random.create();
    private final Set<Sprite> cachedSprites = new HashSet<>();
    private final FluidEntityConsumer fluidConsumer = new FluidEntityConsumer();

    private BlockState spriteState;
    private BlockState entityState;
    private String entityNbt;
    private ClientWorld entityClientWorld;
    private BlockEntity blockEntity;
    private World blockWorld;
    private boolean entityErrored;

    public void draw(
        BlockForm form,
        BlockState state,
        MatrixStack matrices,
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

        MinecraftClient mc = MinecraftClient.getInstance();
        BlockRenderManager manager = mc.getBlockRenderManager();

        this.view.configure(state, form.biome.get(), light);
        this.ensureSprites(manager, state);
        SodiumSpriteHook.markActive(this.cachedSprites);

        BlockGridLayout layout = BlockGridLayout.from(form);

        if (layout.isRepeated())
        {
            this.drawRepeated(form, state, layout, manager, matrices, consumers, light, overlay, transition, includeDamage);

            return;
        }

        BlockRenderType renderType = state.getRenderType();

        if (renderType == BlockRenderType.MODEL)
        {
            BlockStateModel model = manager.getModel(state);
            RenderLayer layer = BakedStructure.getEntityLayer(BlockRenderLayers.getBlockLayer(state).isTranslucent());

            this.random.setSeed(42L);
            manager.getModelRenderer().render(this.view, model.getParts(this.random), state, BlockPos.ORIGIN, matrices, consumers.getBuffer(layer), false, overlay);
        }

        FluidState fluid = state.getFluidState();

        if (form.renderFluid.get() && !fluid.isEmpty())
        {
            MatrixStack.Entry entry = matrices.peek();

            this.fluidConsumer.configure(consumers.getBuffer(TexturedRenderLayers.getItemTranslucentCull()), entry.getPositionMatrix(), entry.getNormalMatrix(), overlay);
            manager.renderFluid(BlockPos.ORIGIN, this.view, this.fluidConsumer, state, fluid);
        }

        boolean drewBlockEntity = false;

        if (state.hasBlockEntity())
        {
            drewBlockEntity = this.renderBlockEntity(form, state, matrices, consumers, light, overlay, transition);
        }

        if (!drewBlockEntity && renderType == BlockRenderType.INVISIBLE)
        {
            manager.renderBlockAsEntity(state, matrices, consumers, light, overlay);
        }

        if (includeDamage && renderType == BlockRenderType.MODEL)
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
        BlockRenderManager manager,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay,
        float transition,
        boolean includeDamage
    )
    {
        BlockRenderType renderType = state.getRenderType();

        matrices.push();

        try
        {
            matrices.translate(layout.originOffsetX(), layout.originOffsetY(), layout.originOffsetZ());

            if (renderType == BlockRenderType.MODEL || (form.renderFluid.get() && !state.getFluidState().isEmpty()))
            {
                this.bakedGrid.draw(state, form.biome.get(), form.renderFluid.get(), layout, matrices, consumers, light, overlay);
            }

            if (state.hasBlockEntity())
            {
                this.drawRepeatedBlockEntities(form, state, layout, manager, matrices, consumers, light, overlay, transition);
            }

            if (includeDamage && renderType == BlockRenderType.MODEL && form.destroyStage.get() > 0F)
            {
                this.renderRepeatedDamage(form, state, layout, manager, matrices, consumers);
            }
        }
        finally
        {
            matrices.pop();
        }
    }

    private void drawRepeatedBlockEntities(
        BlockForm form,
        BlockState state,
        BlockGridLayout layout,
        BlockRenderManager manager,
        MatrixStack matrices,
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

                    matrices.push();
                    matrices.translate(layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));

                    boolean ok = state.hasBlockEntity() && this.renderBlockEntity(form, state, matrices, consumers, light, overlay, transition);

                    if (!ok && state.getRenderType() == BlockRenderType.INVISIBLE)
                    {
                        manager.renderBlockAsEntity(state, matrices, consumers, light, overlay);
                    }

                    matrices.pop();
                    drawn += 1;
                }
            }
        }
    }

    private void renderRepeatedDamage(
        BlockForm form,
        BlockState state,
        BlockGridLayout layout,
        BlockRenderManager manager,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers
    )
    {
        int stage = MathUtils.clamp((int) Math.ceil(form.destroyStage.get()) - 1, 0, ModelBaker.BLOCK_DESTRUCTION_RENDER_LAYERS.size() - 1);
        RenderLayer layer = ModelBaker.BLOCK_DESTRUCTION_RENDER_LAYERS.get(stage);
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

                    matrices.push();
                    matrices.translate(layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));

                    VertexConsumer consumer = new OverlayVertexConsumer(consumers.getBuffer(layer), matrices.peek(), 1F);

                    manager.renderDamage(state, BlockPos.ORIGIN, this.view, matrices, consumer);
                    matrices.pop();
                    drawn += 1;
                }
            }
        }
    }

    private void renderDamage(BlockForm form, BlockState state, BlockRenderManager manager, MatrixStack matrices, CustomVertexConsumerProvider consumers)
    {
        float stageValue = form.destroyStage.get();

        if (stageValue <= 0F)
        {
            return;
        }

        int stage = MathUtils.clamp((int) Math.ceil(stageValue) - 1, 0, ModelBaker.BLOCK_DESTRUCTION_RENDER_LAYERS.size() - 1);
        RenderLayer layer = ModelBaker.BLOCK_DESTRUCTION_RENDER_LAYERS.get(stage);
        VertexConsumer consumer = new OverlayVertexConsumer(consumers.getBuffer(layer), matrices.peek(), 1F);

        manager.renderDamage(state, BlockPos.ORIGIN, this.view, matrices, consumer);
    }

    private boolean renderBlockEntity(
        BlockForm form,
        BlockState state,
        MatrixStack matrices,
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

        BlockEntityRenderManager dispatcher = MinecraftClient.getInstance().getBlockEntityRenderDispatcher();
        BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = dispatcher.get(this.blockEntity);

        if (renderer == null)
        {
            return false;
        }

        World targetWorld = this.blockWorld != null ? this.blockWorld : MinecraftClient.getInstance().world;

        if (targetWorld != null)
        {
            this.blockEntity.setWorld(targetWorld);
        }

        this.applyOpenProgress(this.blockEntity, MathUtils.clamp(getOpenProgress(form), 0F, 1F));

        try
        {
            BlockEntityRenderState renderState = dispatcher.getRenderState(this.blockEntity, transition, null);
            if (renderState == null)
            {
                return false;
            }
            renderState.lightmapCoordinates = light;
            FormRenderCommands.get().render(queue -> dispatcher.render(renderState, matrices, queue, new CameraRenderState()));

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

        if (state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE
            && form.getParentForm() instanceof BlockForm other && other.blockState.get().isOf(state.getBlock()))
        {
            return Math.max(progress, other.openProgress.get());
        }

        return progress;
    }

    private void applyOpenProgress(BlockEntity entity, float progress)
    {
        if (entity instanceof ChestBlockEntity chest)
        {
            ChestLidAnimator animator = ((ChestBlockEntityAccessor) chest).bbs$getLidAnimator();

            ((ChestLidAnimatorAccessor) animator).bbs$setProgress(progress);
            ((ChestLidAnimatorAccessor) animator).bbs$setLastProgress(progress);
        }
        else if (entity instanceof EnderChestBlockEntity enderChest)
        {
            ChestLidAnimator animator = ((EnderChestBlockEntityAccessor) enderChest).bbs$getLidAnimator();

            ((ChestLidAnimatorAccessor) animator).bbs$setProgress(progress);
            ((ChestLidAnimatorAccessor) animator).bbs$setLastProgress(progress);
        }
        else if (entity instanceof ShulkerBoxBlockEntity shulker)
        {
            ((ShulkerBoxBlockEntityAccessor) shulker).bbs$setAnimationProgress(progress);
            ((ShulkerBoxBlockEntityAccessor) shulker).bbs$setPrevAnimationProgress(progress);
        }
        else if (entity instanceof EnchantingTableBlockEntity table)
        {
            table.pageTurningSpeed = progress;
            table.nextPageTurningSpeed = progress;
        }
    }

    private void ensureBlockEntity(BlockState state, String nbtText)
    {
        ClientWorld client = MinecraftClient.getInstance().world;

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

        if (!(state.getBlock() instanceof BlockEntityProvider provider))
        {
            return;
        }

        try
        {
            BlockEntity created = null;
            NbtCompound parsedNbt = null;

            if (nbtText != null && !nbtText.trim().isEmpty())
            {
                parsedNbt = StringNbtReader.readCompound(nbtText.trim());
            }

            if (parsedNbt != null && parsedNbt.contains("id"))
            {
                created = BlockEntity.createFromNbt(BlockPos.ORIGIN, state, parsedNbt, client.getRegistryManager());
            }

            if (created == null)
            {
                created = provider.createBlockEntity(BlockPos.ORIGIN, state);

                if (created != null && parsedNbt != null)
                {
                    created.read(NbtReadView.create(ErrorReporter.EMPTY, client.getRegistryManager(), parsedNbt));
                }
            }

            if (created != null)
            {
                this.blockEntity = created;

                Map<BlockPos, NbtCompound> entityMap = parsedNbt != null
                    ? Collections.singletonMap(BlockPos.ORIGIN, parsedNbt)
                    : Collections.emptyMap();
                StructureRenderData data = StructureRenderData.create(
                    "bbs:block_form",
                    new Vec3i(1, 1, 1),
                    Collections.singletonMap(BlockPos.ORIGIN, state),
                    entityMap
                );

                this.blockWorld = StructureWorld.create(data, Collections.singletonMap(BlockPos.ORIGIN, created));
            }
        }
        catch (Exception ex)
        {
            this.entityErrored = true;
        }
    }

    private void ensureSprites(BlockRenderManager manager, BlockState state)
    {
        if (Objects.equals(this.spriteState, state))
        {
            return;
        }

        this.spriteState = state;
        this.cachedSprites.clear();

        if (state.getRenderType() == BlockRenderType.MODEL)
        {
            BlockStateModel model = manager.getModel(state);

            this.random.setSeed(42L);

            for (BlockModelPart part : model.getParts(this.random))
            {
                for (Direction direction : DIRECTIONS)
                {
                    for (BakedQuad quad : part.getQuads(direction))
                    {
                        this.cachedSprites.add(quad.sprite());
                    }
                }
                for (BakedQuad quad : part.getQuads(null))
                {
                    this.cachedSprites.add(quad.sprite());
                }
            }
        }

        FluidState fluid = state.getFluidState();

        if (!fluid.isEmpty())
        {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getFluid());

            if (handler != null)
            {
                for (Sprite sprite : handler.getFluidSprites(this.view, BlockPos.ORIGIN, fluid))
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
        public VertexConsumer vertex(float x, float y, float z)
        {
            this.position.set(x, y, z, 1F);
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
        public VertexConsumer texture(float u, float v)
        {
            this.delegate.texture(u, v);
            this.delegate.overlay(this.overlay);

            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v)
        {
            this.delegate.overlay(u, v);

            return this;
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            this.delegate.light(u, v);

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
        public VertexConsumer color(int argb)
        {
            return this.color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255);
        }

        @Override
        public VertexConsumer lineWidth(float width)
        {
            this.delegate.lineWidth(width);
            return this;
        }
    }
}
