package mchorse.bbs_mod.platform;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.TagParser;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.Set;
import java.util.UUID;

/** Reads and writes NBT. What is not there, or is of another type, reads as zero, as an empty text or as an empty compound. */
public final class Tags
{
    private Tags()
    {}

    /** Reads a text that is a whole compound. */
    public static CompoundTag parse(String text) throws CommandSyntaxException
    {
        return TagParser.parseTag(text);
    }

    /** Reads the compound a text starts with, whatever comes after it. */
    public static CompoundTag parseStart(String text) throws CommandSyntaxException
    {
        return new TagParser(new StringReader(text)).readStruct();
    }

    /** The version of the data this game saves. */
    public static int dataVersion()
    {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    public static Set<String> keys(CompoundTag tag)
    {
        return tag.getAllKeys();
    }

    /** @param type one of the types of {@link Tag} */
    public static boolean has(CompoundTag tag, String key, int type)
    {
        return tag.contains(key, type);
    }

    public static boolean getBoolean(CompoundTag tag, String key)
    {
        return tag.getBoolean(key);
    }

    public static byte getByte(CompoundTag tag, String key)
    {
        return tag.getByte(key);
    }

    public static short getShort(CompoundTag tag, String key)
    {
        return tag.getShort(key);
    }

    public static int getInt(CompoundTag tag, String key)
    {
        return tag.getInt(key);
    }

    public static float getFloat(CompoundTag tag, String key)
    {
        return tag.getFloat(key);
    }

    public static double getDouble(CompoundTag tag, String key)
    {
        return tag.getDouble(key);
    }

    public static String getString(CompoundTag tag, String key)
    {
        return tag.getString(key);
    }

    public static byte[] getByteArray(CompoundTag tag, String key)
    {
        return tag.getByteArray(key);
    }

    public static CompoundTag getCompound(CompoundTag tag, String key)
    {
        return tag.getCompound(key);
    }

    /** @return the list, or an empty one when what it has is not of the type */
    public static ListTag getList(CompoundTag tag, String key, int type)
    {
        return tag.getList(key, type);
    }

    public static int getInt(ListTag list, int index)
    {
        return list.getInt(index);
    }

    public static double getDouble(ListTag list, int index)
    {
        return list.getDouble(index);
    }

    public static CompoundTag getCompound(ListTag list, int index)
    {
        return list.getCompound(index);
    }

    public static ListTag getList(ListTag list, int index)
    {
        return list.getList(index);
    }

    /** @return {@code null} when it has none */
    public static UUID getUuid(CompoundTag tag, String key)
    {
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    public static void putUuid(CompoundTag tag, String key, UUID uuid)
    {
        tag.putUUID(key, uuid);
    }

    public static Number number(NumericTag tag)
    {
        return tag.getAsNumber();
    }

    public static String text(StringTag tag)
    {
        return tag.getAsString();
    }

    public static int[] getIntArray(CompoundTag tag, String key)
    {
        return tag.getIntArray(key);
    }

    public static long[] getLongArray(CompoundTag tag, String key)
    {
        return tag.getLongArray(key);
    }
}
