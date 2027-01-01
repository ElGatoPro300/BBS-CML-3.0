package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Results;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class PovClientBlocks
{
    public static String capture(BlockState block)
    {
        return Results.orThrow(BlockState.CODEC.encodeStart(NbtOps.INSTANCE, block)).toString();
    }

    public static BlockState resolve(String snapshot)
    {
        try
        {
            if (snapshot.startsWith("{"))
            {
                return BlockState.CODEC.parse(NbtOps.INSTANCE, TagParser.parseTag(snapshot)).result().orElse(Blocks.STONE.defaultBlockState());
            }
            ResourceLocation id = ResourceLocation.tryParse(snapshot);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id))
            {
                return GameRegistries.value(BuiltInRegistries.BLOCK, id).defaultBlockState();
            }
        }
        catch (Exception ignored)
        {}
        return Blocks.STONE.defaultBlockState();
    }

    private PovClientBlocks()
    {}
}
