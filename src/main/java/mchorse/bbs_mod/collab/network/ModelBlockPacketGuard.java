package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.platform.BlockEntities;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Guards vanilla block entity update packets against exceeding Minecraft's 8 MiB play-packet
 * ceiling when a model block embeds large form data.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class ModelBlockPacketGuard
{
    /** Headroom below vanilla's 8 MiB limit for packet ID, position, and compression framing. */
    public static final int MAX_NBT_BYTES = 4 * 1024 * 1024;

    private ModelBlockPacketGuard()
    {}

    public static boolean isOversized(BlockEntity entity)
    {
        return nbtSize(entity) > MAX_NBT_BYTES;
    }

    public static int nbtSize(BlockEntity entity)
    {
        if (entity == null || entity.getLevel() == null)
        {
            return 0;
        }

        FriendlyByteBuf buffer = PacketByteBufs.create();

        try
        {
            buffer.writeNbt(BlockEntities.update(entity, entity.getLevel().registryAccess()));

            return buffer.readableBytes();
        }
        catch (Exception e)
        {
            return Integer.MAX_VALUE;
        }
        finally
        {
            buffer.release();
        }
    }
}
