package mchorse.bbs_mod.platform;

import net.minecraft.SharedConstants;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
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
        return TagParser.parseCompoundFully(text);
    }

    /** Reads the compound a text starts with, whatever comes after it. */
    public static CompoundTag parseStart(String text) throws CommandSyntaxException
    {
        return TagParser.parseCompoundAsArgument(new StringReader(text));
    }

    /** The version of the data this game saves. */
    public static int dataVersion()
    {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    public static Set<String> keys(CompoundTag tag)
    {
        return tag.keySet();
    }

    /** @param type one of the types of {@link Tag} */
    public static boolean has(CompoundTag tag, String key, int type)
    {
        Tag value = tag.get(key);

        return value != null && value.getId() == type;
    }

    public static boolean getBoolean(CompoundTag tag, String key)
    {
        return tag.getBooleanOr(key, false);
    }

    public static byte getByte(CompoundTag tag, String key)
    {
        return tag.getByteOr(key, (byte) 0);
    }

    public static short getShort(CompoundTag tag, String key)
    {
        return tag.getShortOr(key, (short) 0);
    }

    public static int getInt(CompoundTag tag, String key)
    {
        return tag.getIntOr(key, 0);
    }

    public static float getFloat(CompoundTag tag, String key)
    {
        return tag.getFloatOr(key, 0F);
    }

    public static double getDouble(CompoundTag tag, String key)
    {
        return tag.getDoubleOr(key, 0D);
    }

    public static String getString(CompoundTag tag, String key)
    {
        return tag.getStringOr(key, "");
    }

    public static byte[] getByteArray(CompoundTag tag, String key)
    {
        return tag.getByteArray(key).orElseGet(() -> new byte[0]);
    }

    public static CompoundTag getCompound(CompoundTag tag, String key)
    {
        return tag.getCompoundOrEmpty(key);
    }

    /** @return the list, or an empty one when what it has is not of the type */
    public static ListTag getList(CompoundTag tag, String key, int type)
    {
        ListTag list = tag.getListOrEmpty(key);

        return list.isEmpty() || list.get(0).getId() == type ? list : new ListTag();
    }

    public static int getInt(ListTag list, int index)
    {
        return list.getIntOr(index, 0);
    }

    public static double getDouble(ListTag list, int index)
    {
        return list.getDoubleOr(index, 0D);
    }

    public static CompoundTag getCompound(ListTag list, int index)
    {
        return list.getCompoundOrEmpty(index);
    }

    public static ListTag getList(ListTag list, int index)
    {
        return list.getListOrEmpty(index);
    }

    /** @return {@code null} when it has none */
    public static UUID getUuid(CompoundTag tag, String key)
    {
        return tag.read(key, UUIDUtil.CODEC).orElse(null);
    }

    public static void putUuid(CompoundTag tag, String key, UUID uuid)
    {
        tag.store(key, UUIDUtil.CODEC, uuid);
    }

    public static Number number(NumericTag tag)
    {
        return tag.box();
    }

    public static String text(StringTag tag)
    {
        return tag.value();
    }

    public static int[] getIntArray(CompoundTag tag, String key)
    {
        return tag.getIntArray(key).orElseGet(() -> new int[0]);
    }

    public static long[] getLongArray(CompoundTag tag, String key)
    {
        return tag.getLongArray(key).orElseGet(() -> new long[0]);
    }
}
