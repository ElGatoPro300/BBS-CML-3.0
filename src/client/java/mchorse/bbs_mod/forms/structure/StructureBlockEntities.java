package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lazily instantiates, caches, and renders block entities belonging to a {@link StructureRenderData},
 * isolating broken block entities and guarding against nested structure recursion.
 */
public class StructureBlockEntities
{
    private static final int MAX_RECURSION_DEPTH = 2;
    private static final ThreadLocal<Integer> RENDER_DEPTH = ThreadLocal.withInitial(() -> 0);

    private List<BlockEntity> entities;
    private final Set<BlockPos> errored = new HashSet<>();
    private World structureWorld;

    public void reset()
    {
        this.entities = null;
        this.structureWorld = null;
        this.errored.clear();
    }

    public void render(StructureRenderData data, MatrixStack matrices, CustomVertexConsumerProvider consumers, boolean applyTint, Color tint)
    {
        int depth = RENDER_DEPTH.get();

        if (depth >= MAX_RECURSION_DEPTH || data == null)
        {
            return;
        }

        RENDER_DEPTH.set(depth + 1);

        try
        {
            this.renderInternal(data, matrices, consumers, applyTint, tint);
        }
        finally
        {
            RENDER_DEPTH.set(depth);
        }
    }

    private void renderInternal(StructureRenderData data, MatrixStack matrices, CustomVertexConsumerProvider consumers, boolean applyTint, Color tint)
    {
        if (!this.ensureInitialized(data))
        {
            return;
        }

        World targetWorld = this.structureWorld != null ? this.structureWorld : MinecraftClient.getInstance().world;
        BlockEntityRenderManager dispatcher = MinecraftClient.getInstance().getBlockEntityRenderDispatcher();
        boolean tinted = applyTint && tint != null;

        if (tinted)
        {
            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
        }

        try
        {
            FormRenderCommands.get().render((queue) ->
            {
                for (BlockEntity blockEntity : this.entities)
                {
                    BlockPos pos = blockEntity.getPos();

                    if (this.errored.contains(pos))
                    {
                        continue;
                    }

                    if (targetWorld != null)
                    {
                        blockEntity.setWorld(targetWorld);
                    }

                    matrices.push();
                    matrices.translate(pos.getX(), pos.getY(), pos.getZ());

                    try
                    {
                        BlockEntityRenderState state = dispatcher.getRenderState(blockEntity, 0F, null);

                        if (state != null)
                        {
                            dispatcher.render(state, matrices, queue, new CameraRenderState());
                        }
                    }
                    catch (Exception ex)
                    {
                        this.errored.add(pos);
                    }
                    finally
                    {
                        matrices.pop();
                    }
                }
            });
        }
        finally
        {
            if (tinted)
            {
                consumers.setSubstitute(null);
            }
        }
    }

    private boolean ensureInitialized(StructureRenderData data)
    {
        if (this.entities != null)
        {
            return true;
        }

        World client = MinecraftClient.getInstance().world;

        if (client == null)
        {
            return false;
        }

        this.entities = new ArrayList<>();
        this.errored.clear();

        Map<BlockPos, BlockEntity> byPos = new HashMap<>();

        for (Map.Entry<BlockPos, NbtCompound> entry : data.getBlockEntities().entrySet())
        {
            try
            {
                BlockEntity blockEntity = BlockEntity.createFromNbt(
                    entry.getKey(),
                    data.getBlockState(entry.getKey()),
                    entry.getValue(),
                    client.getRegistryManager()
                );

                if (blockEntity != null)
                {
                    this.entities.add(blockEntity);
                    byPos.put(entry.getKey(), blockEntity);
                }
            }
            catch (Exception ex)
            {
                this.errored.add(entry.getKey());
            }
        }

        this.structureWorld = StructureWorld.create(data, byPos);

        return true;
    }
}
