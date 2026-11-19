package mchorse.bbs_mod.film.pov;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class PovClientBlocks
{
    public static String capture(BlockState block)
    {
        return BlockState.CODEC.encodeStart(NbtOps.INSTANCE, block).getOrThrow().toString();
    }

    public static BlockState resolve(String snapshot)
    {
        try
        {
            if (snapshot.startsWith("{"))
            {
                return BlockState.CODEC.parse(NbtOps.INSTANCE, TagParser.parseCompoundFully(snapshot)).result().orElse(Blocks.STONE.defaultBlockState());
            }
            Identifier id = Identifier.tryParse(snapshot);
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id))
            {
                return BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
            }
        }
        catch (Exception ignored)
        {}
        return Blocks.STONE.defaultBlockState();
    }

    private PovClientBlocks()
    {}
}
