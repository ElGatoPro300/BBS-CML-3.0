import mchorse.bbs_mod.utils.SavedBlockStates;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/** Checks that the blocks of a project are read whichever version wrote them, and always written in the same way. */
public final class SavedBlockStatesCheck
{
    public static void main(String[] args)
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        BlockState plain = Blocks.OAK_STAIRS.defaultBlockState();
        BlockState turned = plain.setValue(StairBlock.HALF, Half.TOP);

        for (BlockState state : new BlockState[] {plain, turned, Blocks.STONE.defaultBlockState()})
        {
            Tag saved = SavedBlockStates.write(state).orElseThrow();

            check(saved instanceof CompoundTag tag && tag.contains("Name") && !tag.contains("id"), "written as " + saved);
            check(SavedBlockStates.read(saved).orElseThrow() == state, "read back from " + saved);
            check(SavedBlockStates.readPalette((CompoundTag) saved) == state, "in a structure, from " + saved);
        }

        for (String[] names : new String[][] {{"Name", "Properties"}, {"id", "properties"}})
        {
            CompoundTag saved = new CompoundTag();
            CompoundTag properties = new CompoundTag();

            saved.putString(names[0], "minecraft:oak_stairs");
            check(SavedBlockStates.read(saved).orElseThrow() == plain, "only its name, from " + saved);

            properties.putString("half", "top");
            saved.put(names[1], properties);
            check(SavedBlockStates.read(saved).orElseThrow() == turned, "with a property, from " + saved);
            check(SavedBlockStates.readPalette(saved) == turned, "in a structure, from " + saved);
        }

        check(SavedBlockStates.read(StringTag.valueOf("minecraft:oak_stairs")).orElseThrow() == plain, "only a text");
        check(SavedBlockStates.read(new CompoundTag()).isEmpty(), "nothing");

        System.out.println("SavedBlockStatesCheck passed");
    }

    private static void check(boolean right, String what)
    {
        if (!right)
        {
            throw new IllegalStateException("A block is not the same: " + what);
        }
    }
}
