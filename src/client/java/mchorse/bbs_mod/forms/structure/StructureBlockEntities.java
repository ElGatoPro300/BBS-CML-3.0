package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.mojang.blaze3d.vertex.PoseStack;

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
    private Level structureWorld;

    public void reset()
    {
        this.entities = null;
        this.structureWorld = null;
        this.errored.clear();
    }

    public void render(StructureRenderData data, PoseStack matrices, CustomVertexConsumerProvider consumers, boolean applyTint, Color tint)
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

    private void renderInternal(StructureRenderData data, PoseStack matrices, CustomVertexConsumerProvider consumers, boolean applyTint, Color tint)
    {
        if (!this.ensureInitialized(data))
        {
            return;
        }

        Level targetWorld = this.structureWorld != null ? this.structureWorld : Minecraft.getInstance().level;
        BlockEntityRenderDispatcher dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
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
                    BlockPos pos = blockEntity.getBlockPos();

                    if (this.errored.contains(pos))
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
                        this.errored.add(pos);
                    }
                    finally
                    {
                        matrices.popPose();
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

        Level client = Minecraft.getInstance().level;

        if (client == null)
        {
            return false;
        }

        this.entities = new ArrayList<>();
        this.errored.clear();

        Map<BlockPos, BlockEntity> byPos = new HashMap<>();

        for (Map.Entry<BlockPos, CompoundTag> entry : data.getBlockEntities().entrySet())
        {
            try
            {
                BlockEntity blockEntity = BlockEntity.loadStatic(
                    entry.getKey(),
                    data.getBlockState(entry.getKey()),
                    entry.getValue(),
                    client.registryAccess()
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
