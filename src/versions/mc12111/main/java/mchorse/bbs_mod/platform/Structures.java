package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;

/** The structures of the game. */
public final class Structures
{
    private Structures()
    {}

    /** Copies the blocks of the world to the structure, but its void ones. */
    public static void capture(StructureTemplate structure, Level world, BlockPos min, Vec3i size, boolean entities)
    {
        structure.fillFromWorld(world, min, size, entities, List.of(Blocks.STRUCTURE_VOID));
    }
}
