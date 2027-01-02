package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.platform.GameRegistries;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * Block states in the files of BBS, which every version has to read whatever version wrote them. Until 26.2 the game names
 * their parts "Name" and "Properties"; since 26.3, "id" and "properties", or only the id. The files keep the older names.
 */
public final class SavedBlockStates
{
    private static final String NAME = "Name";
    private static final String PROPERTIES = "Properties";
    private static final String NEWER_NAME = "id";
    private static final String NEWER_PROPERTIES = "properties";

    /** Whether the game of this version has the newer names. */
    private static final boolean NEWER = BlockState.CODEC.encodeStart(NbtOps.INSTANCE, Blocks.OAK_STAIRS.defaultBlockState()).result()
        .filter((tag) -> tag instanceof CompoundTag compound && compound.contains(NAME)).isEmpty();

    private SavedBlockStates()
    {}

    /** @return nothing when it is not a block that there is */
    public static Optional<BlockState> read(Tag saved)
    {
        return BlockState.CODEC.parse(NbtOps.INSTANCE, named(saved, NEWER)).result();
    }

    /** The one of a structure: a property that there is not any more is left out, and air when the block is not there. */
    public static BlockState readPalette(CompoundTag saved)
    {
        return NbtUtils.readBlockState(GameRegistries.blocks(), named(saved, NEWER));
    }

    public static Optional<Tag> write(BlockState state)
    {
        return BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).result().map((tag) -> named(tag, false));
    }

    private static CompoundTag named(Tag saved, boolean newer)
    {
        CompoundTag out = new CompoundTag();
        Tag name = saved instanceof StringTag ? saved : null;
        Tag properties = null;

        if (saved instanceof CompoundTag compound)
        {
            name = compound.contains(NAME) ? compound.get(NAME) : compound.get(NEWER_NAME);
            properties = compound.contains(PROPERTIES) ? compound.get(PROPERTIES) : compound.get(NEWER_PROPERTIES);
        }

        if (name != null)
        {
            out.put(newer ? NEWER_NAME : NAME, name);
        }

        if (properties != null)
        {
            out.put(newer ? NEWER_PROPERTIES : PROPERTIES, properties);
        }

        return out;
    }
}
