package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;

/** The structures of the game. */
public final class Structures
{
    private Structures()
    {}

    /** Copies the blocks of the world to a new structure, but its void ones. */
    public static StructureTemplate capture(ServerLevel world, BlockPos min, Vec3i size, boolean entities)
    {
        StructureTemplate template = new StructureTemplate();

        template.fillFromWorld(world, min, size, entities, List.of(Blocks.STRUCTURE_VOID));

        return template;
    }

    /** Copies the blocks of the world to a structure of the game, and writes its file. */
    public static boolean save(ServerLevel world, Identifier id, BlockPos min, Vec3i size, boolean entities)
    {
        StructureTemplateManager manager = world.getStructureManager();
        StructureTemplate template = manager.getOrCreate(id);

        template.fillFromWorld(world, min, size, entities, List.of(Blocks.STRUCTURE_VOID));

        return manager.save(id);
    }
}
