package mchorse.bbs_mod.forms.structure.io;

import mchorse.bbs_mod.forms.structure.StructurePaletteOverrides;
import mchorse.bbs_mod.forms.structure.StructureRenderData;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parsers for community schematic formats: Sponge Schematic ({@code .schem} v2/v3)
 * and Litematica ({@code .litematic}). Produces standard {@link StructureRenderData}.
 */
public final class StructureFormatParsers
{
    public static StructureRenderData parseAny(String id, NbtCompound root)
    {
        if (root == null)
        {
            return null;
        }

        if (root.contains("Regions", NbtElement.COMPOUND_TYPE))
        {
            return parseLitematic(id, root);
        }

        if (root.contains("Schematic", NbtElement.COMPOUND_TYPE))
        {
            return parseSpongeV3(id, root.getCompound("Schematic"));
        }

        if (root.contains("BlockData", NbtElement.BYTE_ARRAY_TYPE) && root.contains("Palette", NbtElement.COMPOUND_TYPE))
        {
            return parseSpongeV2(id, root);
        }

        return StructureRenderData.parse(id, root);
    }

    private static StructureRenderData parseSpongeV2(String id, NbtCompound root)
    {
        int width = root.getShort("Width") & 0xFFFF;
        int height = root.getShort("Height") & 0xFFFF;
        int length = root.getShort("Length") & 0xFFFF;
        NbtCompound paletteNbt = root.getCompound("Palette");
        byte[] blockData = root.getByteArray("BlockData");
        NbtList blockEntitiesList = root.getList("BlockEntities", NbtElement.COMPOUND_TYPE);

        return decodeSponge(id, width, height, length, paletteNbt, blockData, blockEntitiesList);
    }

    private static StructureRenderData parseSpongeV3(String id, NbtCompound schematic)
    {
        int width = schematic.getShort("Width") & 0xFFFF;
        int height = schematic.getShort("Height") & 0xFFFF;
        int length = schematic.getShort("Length") & 0xFFFF;
        NbtCompound blocksContainer = schematic.getCompound("Blocks");
        NbtCompound paletteNbt = blocksContainer.getCompound("Palette");
        byte[] blockData = blocksContainer.getByteArray("Data");
        NbtList blockEntitiesList = blocksContainer.getList("BlockEntities", NbtElement.COMPOUND_TYPE);

        return decodeSponge(id, width, height, length, paletteNbt, blockData, blockEntitiesList);
    }

    private static StructureRenderData decodeSponge(
        String id,
        int width,
        int height,
        int length,
        NbtCompound paletteNbt,
        byte[] data,
        NbtList blockEntitiesList
    )
    {
        if (width <= 0 || height <= 0 || length <= 0 || data.length == 0)
        {
            return StructureRenderData.create(id, new Vec3i(1, 1, 1), Map.of(), Map.of());
        }

        int maxIndex = 0;

        for (String key : paletteNbt.getKeys())
        {
            maxIndex = Math.max(maxIndex, paletteNbt.getInt(key));
        }

        BlockState[] palette = new BlockState[maxIndex + 1];

        for (String key : paletteNbt.getKeys())
        {
            int idx = paletteNbt.getInt(key);

            if (idx >= 0 && idx < palette.length)
            {
                BlockState state = StructurePaletteOverrides.parseState(key);

                palette[idx] = state == null ? Blocks.AIR.getDefaultState() : state;
            }
        }

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        int index = 0;
        int bytePos = 0;
        int total = width * height * length;

        while (bytePos < data.length && index < total)
        {
            int value = 0;
            int shift = 0;

            while (bytePos < data.length)
            {
                int b = data[bytePos++] & 0xFF;

                value |= (b & 0x7F) << shift;

                if ((b & 0x80) == 0)
                {
                    break;
                }

                shift += 7;

                if (shift > 35)
                {
                    break;
                }
            }

            if (value >= 0 && value < palette.length)
            {
                BlockState state = palette[value];

                if (state != null && !state.isAir() && !state.isOf(Blocks.STRUCTURE_VOID))
                {
                    int y = index / (width * length);
                    int rem = index % (width * length);
                    int z = rem / width;
                    int x = rem % width;

                    blocks.put(new BlockPos(x, y, z), state);
                }
            }

            index += 1;
        }

        Map<BlockPos, NbtCompound> blockEntities = new LinkedHashMap<>();

        for (int i = 0; i < blockEntitiesList.size(); i++)
        {
            NbtCompound entry = blockEntitiesList.getCompound(i);
            int[] pos = entry.getIntArray("Pos");

            if (pos.length < 3)
            {
                continue;
            }

            BlockPos bp = new BlockPos(pos[0], pos[1], pos[2]);
            NbtCompound tag = entry.contains("Data", NbtElement.COMPOUND_TYPE)
                ? entry.getCompound("Data").copy()
                : entry.copy();

            if (!tag.contains("id") && entry.contains("Id", NbtElement.STRING_TYPE))
            {
                tag.putString("id", entry.getString("Id"));
            }

            blockEntities.put(bp, tag);
        }

        return StructureRenderData.create(id, new Vec3i(width, height, length), blocks, blockEntities);
    }

    private static StructureRenderData parseLitematic(String id, NbtCompound root)
    {
        NbtCompound regions = root.getCompound("Regions");

        if (regions.isEmpty())
        {
            return StructureRenderData.create(id, new Vec3i(1, 1, 1), Map.of(), Map.of());
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        Map<BlockPos, BlockState> rawBlocks = new LinkedHashMap<>();
        Map<BlockPos, NbtCompound> rawBlockEntities = new LinkedHashMap<>();
        List<StructureRenderData.EntityEntry> rawEntities = new ArrayList<>();

        for (String regionName : regions.getKeys())
        {
            NbtCompound region = regions.getCompound(regionName);
            NbtCompound posNbt = region.getCompound("Position");
            NbtCompound sizeNbt = region.getCompound("Size");
            int rx = posNbt.getInt("x");
            int ry = posNbt.getInt("y");
            int rz = posNbt.getInt("z");
            int sx = sizeNbt.getInt("x");
            int sy = sizeNbt.getInt("y");
            int sz = sizeNbt.getInt("z");

            int absX = Math.abs(sx);
            int absY = Math.abs(sy);
            int absZ = Math.abs(sz);
            int baseX = sx < 0 ? rx + sx + 1 : rx;
            int baseY = sy < 0 ? ry + sy + 1 : ry;
            int baseZ = sz < 0 ? rz + sz + 1 : rz;

            NbtList paletteNbt = region.getList("BlockStatePalette", NbtElement.COMPOUND_TYPE);
            BlockState[] palette = new BlockState[paletteNbt.size()];

            for (int i = 0; i < palette.length; i++)
            {
                palette[i] = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), paletteNbt.getCompound(i));
            }

            long[] states = region.getLongArray("BlockStates");
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.length - 1)));
            long mask = (1L << bits) - 1L;
            long total = (long) absX * absY * absZ;

            for (long i = 0; i < total; i++)
            {
                int stateIdx = readPacked(states, i, bits, mask);

                if (stateIdx < 0 || stateIdx >= palette.length)
                {
                    continue;
                }

                BlockState state = palette[stateIdx];

                if (state == null || state.isAir() || state.isOf(Blocks.STRUCTURE_VOID))
                {
                    continue;
                }

                int y = (int) (i / ((long) absX * absZ));
                int rem = (int) (i % ((long) absX * absZ));
                int z = rem / absX;
                int x = rem % absX;
                int wx = baseX + x;
                int wy = baseY + y;
                int wz = baseZ + z;

                minX = Math.min(minX, wx);
                minY = Math.min(minY, wy);
                minZ = Math.min(minZ, wz);
                maxX = Math.max(maxX, wx);
                maxY = Math.max(maxY, wy);
                maxZ = Math.max(maxZ, wz);

                rawBlocks.put(new BlockPos(wx, wy, wz), state);
            }

            NbtList tileEntities = region.getList("TileEntities", NbtElement.COMPOUND_TYPE);

            for (int i = 0; i < tileEntities.size(); i++)
            {
                NbtCompound te = tileEntities.getCompound(i);
                BlockPos bp = new BlockPos(baseX + te.getInt("x"), baseY + te.getInt("y"), baseZ + te.getInt("z"));

                rawBlockEntities.put(bp, te.copy());
            }

            NbtList entities = region.getList("Entities", NbtElement.COMPOUND_TYPE);

            for (int i = 0; i < entities.size(); i++)
            {
                NbtCompound ent = entities.getCompound(i);
                NbtList posList = ent.getList("Pos", NbtElement.DOUBLE_TYPE);

                if (posList.size() >= 3)
                {
                    rawEntities.add(new StructureRenderData.EntityEntry(
                        new Vec3d(baseX + posList.getDouble(0), baseY + posList.getDouble(1), baseZ + posList.getDouble(2)),
                        ent.copy()
                    ));
                }
            }
        }

        if (rawBlocks.isEmpty())
        {
            return StructureRenderData.create(id, new Vec3i(1, 1, 1), Map.of(), Map.of());
        }

        Map<BlockPos, BlockState> normalizedBlocks = new LinkedHashMap<>(rawBlocks.size());
        Map<BlockPos, NbtCompound> normalizedEntities = new LinkedHashMap<>(rawBlockEntities.size());
        List<StructureRenderData.EntityEntry> normalizedDecor = new ArrayList<>(rawEntities.size());

        for (Map.Entry<BlockPos, BlockState> e : rawBlocks.entrySet())
        {
            BlockPos p = e.getKey();

            normalizedBlocks.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), e.getValue());
        }

        for (Map.Entry<BlockPos, NbtCompound> e : rawBlockEntities.entrySet())
        {
            BlockPos p = e.getKey();

            normalizedEntities.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), e.getValue());
        }

        for (StructureRenderData.EntityEntry entry : rawEntities)
        {
            normalizedDecor.add(new StructureRenderData.EntityEntry(
                entry.pos().subtract(minX, minY, minZ),
                entry.nbt()
            ));
        }

        Vec3i size = new Vec3i(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);

        return StructureRenderData.createWithEntities(id, size, normalizedBlocks, normalizedEntities, normalizedDecor);
    }

    private static int readPacked(long[] data, long index, int bits, long mask)
    {
        long startBit = index * bits;
        int startLong = (int) (startBit >>> 6);
        int endLong = (int) ((startBit + bits - 1) >>> 6);
        int bitOffset = (int) (startBit & 63L);

        if (startLong < 0 || startLong >= data.length)
        {
            return 0;
        }

        if (startLong == endLong || endLong >= data.length)
        {
            return (int) ((data[startLong] >>> bitOffset) & mask);
        }

        int lowerBits = 64 - bitOffset;

        return (int) (((data[startLong] >>> bitOffset) | (data[endLong] << lowerBits)) & mask);
    }

    private StructureFormatParsers()
    {}
}
