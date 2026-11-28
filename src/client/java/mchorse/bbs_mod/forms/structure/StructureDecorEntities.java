package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.GlowItemFrameEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtReadView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lazily instantiates and renders decorative entities (paintings, item frames, armor stands)
 * embedded inside a structure template, with error isolation and filter support.
 */
public class StructureDecorEntities
{
    private record DecorInstance(Entity entity, Vec3d pos)
    {}

    private List<DecorInstance> instances;
    private ClientWorld cachedWorld;
    private final Set<Integer> errored = new HashSet<>();

    public void reset()
    {
        this.instances = null;
        this.cachedWorld = null;
        this.errored.clear();
    }

    public void render(
        StructureRenderData data,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        float tickDelta,
        StructureFilter filter
    )
    {
        if (data == null || data.getEntities().isEmpty())
        {
            return;
        }

        if (!this.ensureInitialized(data))
        {
            return;
        }

        EntityRenderManager dispatcher = MinecraftClient.getInstance().getEntityRenderDispatcher();
        int total = this.instances.size();

        for (int i = 0; i < total; i++)
        {
            if (this.errored.contains(i))
            {
                continue;
            }

            DecorInstance inst = this.instances.get(i);

            if (filter != null && filter.isActive()
                && !filter.test((float) inst.pos().x, (float) inst.pos().y, (float) inst.pos().z, i, total))
            {
                continue;
            }

            matrices.push();
            matrices.translate(inst.pos().x, inst.pos().y, inst.pos().z);

            try
            {
                EntityPreviewRenderHelper.renderEntity(inst.entity(), matrices, tickDelta, light);
            }
            catch (Exception ex)
            {
                this.errored.add(i);
            }
            finally
            {
                matrices.pop();
            }
        }
    }

    private boolean ensureInitialized(StructureRenderData data)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            return false;
        }

        if (this.instances != null && this.cachedWorld == world)
        {
            return true;
        }

        this.cachedWorld = world;
        this.instances = new ArrayList<>();
        this.errored.clear();

        for (StructureRenderData.EntityEntry entry : data.getEntities())
        {
            try
            {
                NbtCompound nbt = entry.nbt().copy();

                nbt.remove("UUID");

                Entity created = EntityType.getEntityFromData(NbtReadView.create(ErrorReporter.EMPTY, world.getRegistryManager(), nbt), world, SpawnReason.LOAD).orElse(null);

                if (created != null && isDecorative(created))
                {
                    created.setPosition(0D, 0D, 0D);
                    this.instances.add(new DecorInstance(created, entry.pos()));
                }
            }
            catch (Exception ignored)
            {}
        }

        return true;
    }

    private static boolean isDecorative(Entity entity)
    {
        return entity instanceof PaintingEntity
            || entity instanceof ItemFrameEntity
            || entity instanceof GlowItemFrameEntity
            || entity instanceof ArmorStandEntity;
    }
}
