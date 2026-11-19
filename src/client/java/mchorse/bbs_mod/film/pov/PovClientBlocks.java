package mchorse.bbs_mod.film.pov;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

public final class PovClientBlocks
{
    public static String capture(BlockState block)
    {
        return BlockState.CODEC.encodeStart(NbtOps.INSTANCE, block).getOrThrow(false, s -> {}).toString();
    }

    public static BlockState resolve(String snapshot)
    {
        try
        {
            if (snapshot.startsWith("{"))
            {
                return BlockState.CODEC.parse(NbtOps.INSTANCE, StringNbtReader.parse(snapshot)).result().orElse(Blocks.STONE.getDefaultState());
            }
            Identifier id = Identifier.tryParse(snapshot);
            if (id != null && Registries.BLOCK.containsId(id))
            {
                return Registries.BLOCK.get(id).getDefaultState();
            }
        }
        catch (Exception ignored)
        {}
        return Blocks.STONE.getDefaultState();
    }

    private PovClientBlocks()
    {}
}
