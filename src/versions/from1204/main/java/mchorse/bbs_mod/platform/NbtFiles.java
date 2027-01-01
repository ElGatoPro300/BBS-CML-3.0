package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/** Compressed NBT files of any size. */
public final class NbtFiles
{
    private NbtFiles()
    {}

    public static CompoundTag read(InputStream stream) throws IOException
    {
        return NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
    }

    public static CompoundTag read(Path file) throws IOException
    {
        return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
    }

    public static void write(CompoundTag data, Path file) throws IOException
    {
        NbtIo.writeCompressed(data, file);
    }
}
