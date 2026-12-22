package mchorse.bbs_mod.film.world;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * Writes the blocks of a set of positions as a Sponge Schematic v3 ({@code .schem}, GZIP NBT). Only blocks, with
 * no block entities, entities or biomes. Positions outside the set stay air.
 */
public final class SpongeSchematicWriter
{
    public static final int MAX_SIDE = 65535;
    public static final long MAX_VOLUME = 64L * 1024L * 1024L;

    private static final int TAG_END = 0;
    private static final int TAG_SHORT = 2;
    private static final int TAG_INT = 3;
    private static final int TAG_LONG = 4;
    private static final int TAG_BYTE_ARRAY = 7;
    private static final int TAG_STRING = 8;
    private static final int TAG_COMPOUND = 10;
    private static final int TAG_INT_ARRAY = 11;

    private SpongeSchematicWriter()
    {}

    /** The result: the file and the corner of the box that holds the blocks, in the coordinates of the source. */
    public record Result(byte[] bytes, int minX, int minY, int minZ, int width, int height, int length, int blocks)
    {}

    /** The smallest x, y and z of the positions. */
    public static int[] minCorner(long[] positions)
    {
        int[] corner = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};

        for (long key : positions)
        {
            corner[0] = Math.min(corner[0], PackedBlockSet.unpackX(key));
            corner[1] = Math.min(corner[1], PackedBlockSet.unpackY(key));
            corner[2] = Math.min(corner[2], PackedBlockSet.unpackZ(key));
        }

        return corner;
    }

    /**
     * @param categories one byte per position (1 visible, 2 light source, 3 occluder), written inside the schematic in
     *                   {@code Metadata.BBSCategory}, laid out like {@code Blocks.Data} but one byte per cell, 0 for none
     * @param offset the {@code Offset} field: how far the min corner is from the load point (min corner - pivot)
     * @param date   epoch milliseconds written in the metadata (a parameter so the output is reproducible)
     */
    public static Result write(BlockSnapshot snapshot, long[] positions, byte[] categories, int[] offset, int dataVersion, String name, long date) throws IOException
    {
        if (positions.length == 0)
        {
            throw new IOException("No blocks to write");
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (long key : positions)
        {
            int x = PackedBlockSet.unpackX(key);
            int y = PackedBlockSet.unpackY(key);
            int z = PackedBlockSet.unpackZ(key);

            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }

        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        int length = maxZ - minZ + 1;

        if (width > MAX_SIDE || height > MAX_SIDE || length > MAX_SIDE || (long) width * height * length > MAX_VOLUME)
        {
            throw new IOException("The visible blocks span " + width + "x" + height + "x" + length + ", too large for a schematic");
        }

        /* Palette: only the states that are used, air first */
        Map<Integer, Integer> remap = new LinkedHashMap<>();
        remap.put(BlockSnapshot.AIR, 0);

        int[] grid = new int[width * height * length];
        byte[] categoryGrid = new byte[grid.length];

        for (int n = 0; n < positions.length; n++)
        {
            long key = positions[n];
            int x = PackedBlockSet.unpackX(key);
            int y = PackedBlockSet.unpackY(key);
            int z = PackedBlockSet.unpackZ(key);
            int state = snapshot.stateAt(x, y, z);

            if (state <= BlockSnapshot.AIR)
            {
                continue;
            }

            int index = remap.computeIfAbsent(state, (s) -> remap.size());

            int cell = ((y - minY) * length + (z - minZ)) * width + (x - minX);

            grid[cell] = index;
            categoryGrid[cell] = categories[n];
        }

        ByteArrayOutputStream data = new ByteArrayOutputStream(grid.length);

        for (int value : grid)
        {
            writeVarInt(data, value);
        }

        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(raw);

        /* Root compound (no name) with the single "Schematic" compound, as the v3 specification asks */
        out.writeByte(TAG_COMPOUND);
        out.writeUTF("");
        out.writeByte(TAG_COMPOUND);
        out.writeUTF("Schematic");

        writeInt(out, "Version", 3);
        writeInt(out, "DataVersion", dataVersion);
        out.writeByte(TAG_COMPOUND);
        out.writeUTF("Metadata");
        writeString(out, "Name", name);
        writeString(out, "Author", "BBS CML Edition");
        out.writeByte(TAG_BYTE_ARRAY);
        out.writeUTF("BBSCategory");
        out.writeInt(categoryGrid.length);
        out.write(categoryGrid);
        out.writeByte(TAG_LONG);
        out.writeUTF("Date");
        out.writeLong(date);
        out.writeByte(TAG_END);
        writeShort(out, "Width", width);
        writeShort(out, "Height", height);
        writeShort(out, "Length", length);
        out.writeByte(TAG_INT_ARRAY);
        out.writeUTF("Offset");
        out.writeInt(3);
        out.writeInt(offset[0]);
        out.writeInt(offset[1]);
        out.writeInt(offset[2]);

        out.writeByte(TAG_COMPOUND);
        out.writeUTF("Blocks");
        out.writeByte(TAG_COMPOUND);
        out.writeUTF("Palette");

        for (Map.Entry<Integer, Integer> entry : remap.entrySet())
        {
            writeInt(out, snapshot.stateName(entry.getKey()), entry.getValue());
        }

        out.writeByte(TAG_END);
        out.writeByte(TAG_BYTE_ARRAY);
        out.writeUTF("Data");
        out.writeInt(data.size());
        data.writeTo(out);
        out.writeByte(TAG_END);

        out.writeByte(TAG_END);
        out.writeByte(TAG_END);
        out.flush();

        ByteArrayOutputStream zipped = new ByteArrayOutputStream();

        try (GZIPOutputStream gzip = new GZIPOutputStream(zipped))
        {
            raw.writeTo(gzip);
        }

        return new Result(zipped.toByteArray(), minX, minY, minZ, width, height, length, positions.length);
    }

    private static void writeInt(DataOutputStream out, String key, int value) throws IOException
    {
        out.writeByte(TAG_INT);
        out.writeUTF(key);
        out.writeInt(value);
    }

    private static void writeShort(DataOutputStream out, String key, int value) throws IOException
    {
        out.writeByte(TAG_SHORT);
        out.writeUTF(key);
        out.writeShort(value);
    }

    private static void writeString(DataOutputStream out, String key, String value) throws IOException
    {
        out.writeByte(TAG_STRING);
        out.writeUTF(key);
        out.writeUTF(value);
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value)
    {
        while ((value & ~0x7F) != 0)
        {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }

        out.write(value);
    }
}
