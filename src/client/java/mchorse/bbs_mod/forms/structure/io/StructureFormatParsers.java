package mchorse.bbs_mod.forms.structure.io;

import mchorse.bbs_mod.forms.structure.StructurePaletteOverrides;
import mchorse.bbs_mod.forms.structure.StructureRenderData;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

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
    public static StructureRenderData parseAny(String id, CompoundTag root)
    {
        if (root == null)
        {
            return null;
        }

        if (root.contains("Regions"))
        {
            return parseLitematic(id, root);
        }

        if (root.contains("Schematic"))
        {
            return parseSpongeV3(id, root.getCompoundOrEmpty("Schematic"));
        }

        if (root.contains("BlockData") && root.contains("Palette"))
        {
            return parseSpongeV2(id, root);
        }

        return StructureRenderData.parse(id, root);
    }

    private static StructureRenderData parseSpongeV2(String id, CompoundTag root)
    {
        int width = root.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = root.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = root.getShortOr("Length", (short) 0) & 0xFFFF;
        CompoundTag paletteNbt = root.getCompoundOrEmpty("Palette");
        byte[] blockData = root.getByteArray("BlockData").orElse(new byte[0]);
        ListTag blockEntitiesList = root.getListOrEmpty("BlockEntities");

        return decodeSponge(id, width, height, length, paletteNbt, blockData, blockEntitiesList);
    }

    private static StructureRenderData parseSpongeV3(String id, CompoundTag schematic)
    {
        int width = schematic.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = schematic.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = schematic.getShortOr("Length", (short) 0) & 0xFFFF;
        CompoundTag blocksContainer = schematic.getCompoundOrEmpty("Blocks");
        CompoundTag paletteNbt = blocksContainer.getCompoundOrEmpty("Palette");
        byte[] blockData = blocksContainer.getByteArray("Data").orElse(new byte[0]);
        ListTag blockEntitiesList = blocksContainer.getListOrEmpty("BlockEntities");

        return decodeSponge(id, width, height, length, paletteNbt, blockData, blockEntitiesList);
    }

    private static StructureRenderData decodeSponge(
        String id,
        int width,
        int height,
        int length,
        CompoundTag paletteNbt,
        byte[] data,
        ListTag blockEntitiesList
    )
    {
        if (width <= 0 || height <= 0 || length <= 0 || data.length == 0)
        {
            return StructureRenderData.create(id, new Vec3i(1, 1, 1), Map.of(), Map.of());
        }

        int maxIndex = 0;

        for (String key : paletteNbt.keySet())
        {
            maxIndex = Math.max(maxIndex, paletteNbt.getIntOr(key, 0));
        }

        BlockState[] palette = new BlockState[maxIndex + 1];

        for (String key : paletteNbt.keySet())
        {
            int idx = paletteNbt.getIntOr(key, 0);

            if (idx >= 0 && idx < palette.length)
            {
                BlockState state = StructurePaletteOverrides.parseState(key);

                palette[idx] = state == null ? Blocks.AIR.defaultBlockState() : state;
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

                if (!StructureRenderData.isHiddenTechnicalBlock(state))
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

        Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>();

        for (int i = 0; i < blockEntitiesList.size(); i++)
        {
            CompoundTag entry = blockEntitiesList.getCompoundOrEmpty(i);
            int[] pos = entry.getIntArray("Pos").orElse(new int[0]);

            if (pos.length < 3)
            {
                continue;
            }

            BlockPos bp = new BlockPos(pos[0], pos[1], pos[2]);
            CompoundTag tag = entry.contains("Data")
                ? entry.getCompoundOrEmpty("Data").copy()
                : entry.copy();

            if (!tag.contains("id") && entry.contains("Id"))
            {
                tag.putString("id", entry.getStringOr("Id", ""));
            }

            blockEntities.put(bp, tag);
        }

        return StructureRenderData.create(id, new Vec3i(width, height, length), blocks, blockEntities);
    }

    private static StructureRenderData parseLitematic(String id, CompoundTag root)
    {
        CompoundTag regions = root.getCompoundOrEmpty("Regions");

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
        Map<BlockPos, CompoundTag> rawBlockEntities = new LinkedHashMap<>();
        List<StructureRenderData.EntityEntry> rawEntities = new ArrayList<>();

        for (String regionName : regions.keySet())
        {
            CompoundTag region = regions.getCompoundOrEmpty(regionName);
            CompoundTag posNbt = region.getCompoundOrEmpty("Position");
            CompoundTag sizeNbt = region.getCompoundOrEmpty("Size");
            int rx = posNbt.getIntOr("x", 0);
            int ry = posNbt.getIntOr("y", 0);
            int rz = posNbt.getIntOr("z", 0);
            int sx = sizeNbt.getIntOr("x", 0);
            int sy = sizeNbt.getIntOr("y", 0);
            int sz = sizeNbt.getIntOr("z", 0);

            int absX = Math.abs(sx);
            int absY = Math.abs(sy);
            int absZ = Math.abs(sz);
            int baseX = sx < 0 ? rx + sx + 1 : rx;
            int baseY = sy < 0 ? ry + sy + 1 : ry;
            int baseZ = sz < 0 ? rz + sz + 1 : rz;

            ListTag paletteNbt = region.getListOrEmpty("BlockStatePalette");
            BlockState[] palette = new BlockState[paletteNbt.size()];

            for (int i = 0; i < palette.length; i++)
            {
                palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, paletteNbt.getCompoundOrEmpty(i));
            }

            long[] states = region.getLongArray("BlockStates").orElse(new long[0]);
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

                if (StructureRenderData.isHiddenTechnicalBlock(state))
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

            ListTag tileEntities = region.getListOrEmpty("TileEntities");

            for (int i = 0; i < tileEntities.size(); i++)
            {
                CompoundTag te = tileEntities.getCompoundOrEmpty(i);
                BlockPos bp = new BlockPos(baseX + te.getIntOr("x", 0), baseY + te.getIntOr("y", 0), baseZ + te.getIntOr("z", 0));

                rawBlockEntities.put(bp, te.copy());
            }

            ListTag entities = region.getListOrEmpty("Entities");

            for (int i = 0; i < entities.size(); i++)
            {
                CompoundTag ent = entities.getCompoundOrEmpty(i);
                ListTag posList = ent.getListOrEmpty("Pos");

                if (posList.size() >= 3)
                {
                    rawEntities.add(new StructureRenderData.EntityEntry(
                        new Vec3(baseX + posList.getDoubleOr(0, 0D), baseY + posList.getDoubleOr(1, 0D), baseZ + posList.getDoubleOr(2, 0D)),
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
        Map<BlockPos, CompoundTag> normalizedEntities = new LinkedHashMap<>(rawBlockEntities.size());
        List<StructureRenderData.EntityEntry> normalizedDecor = new ArrayList<>(rawEntities.size());

        for (Map.Entry<BlockPos, BlockState> e : rawBlocks.entrySet())
        {
            BlockPos p = e.getKey();

            normalizedBlocks.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), e.getValue());
        }

        for (Map.Entry<BlockPos, CompoundTag> e : rawBlockEntities.entrySet())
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
