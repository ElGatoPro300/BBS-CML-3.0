package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;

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
    private record DecorInstance(Entity entity, Vec3 pos)
    {}

    private List<DecorInstance> instances;
    private ClientLevel cachedWorld;
    private final Set<Integer> errored = new HashSet<>();

    public void reset()
    {
        this.instances = null;
        this.cachedWorld = null;
        this.errored.clear();
    }

    public void render(
        StructureRenderData data,
        PoseStack matrices,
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

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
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

            matrices.pushPose();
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
                matrices.popPose();
            }
        }
    }

    private boolean ensureInitialized(StructureRenderData data)
    {
        ClientLevel world = Minecraft.getInstance().level;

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
                CompoundTag nbt = entry.nbt().copy();

                nbt.remove("UUID");

                Entity created = EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, world.registryAccess(), nbt), world, EntitySpawnReason.LOAD).orElse(null);

                if (created != null && isDecorative(created))
                {
                    created.setPos(0D, 0D, 0D);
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
        return entity instanceof Painting
            || entity instanceof ItemFrame
            || entity instanceof GlowItemFrame
            || entity instanceof ArmorStand;
    }
}
