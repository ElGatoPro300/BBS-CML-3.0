package mchorse.bbs_mod.forms.structure.io;

import mchorse.bbs_mod.forms.structure.StructurePaletteOverrides;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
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

        if (Tags.has(root, "Regions", Tag.TAG_COMPOUND))
        {
            return parseLitematic(id, root);
        }

        if (Tags.has(root, "Schematic", Tag.TAG_COMPOUND))
        {
            return parseSpongeV3(id, Tags.getCompound(root, "Schematic"));
        }

        if (Tags.has(root, "BlockData", Tag.TAG_BYTE_ARRAY) && Tags.has(root, "Palette", Tag.TAG_COMPOUND))
        {
            return parseSpongeV2(id, root);
        }

        return StructureRenderData.parse(id, root);
    }

    private static StructureRenderData parseSpongeV2(String id, CompoundTag root)
    {
        int width = Tags.getShort(root, "Width") & 0xFFFF;
        int height = Tags.getShort(root, "Height") & 0xFFFF;
        int length = Tags.getShort(root, "Length") & 0xFFFF;
        CompoundTag paletteNbt = Tags.getCompound(root, "Palette");
        byte[] blockData = Tags.getByteArray(root, "BlockData");
        ListTag blockEntitiesList = Tags.getList(root, "BlockEntities", Tag.TAG_COMPOUND);

        return decodeSponge(id, width, height, length, paletteNbt, blockData, blockEntitiesList);
    }

    private static StructureRenderData parseSpongeV3(String id, CompoundTag schematic)
    {
        int width = Tags.getShort(schematic, "Width") & 0xFFFF;
        int height = Tags.getShort(schematic, "Height") & 0xFFFF;
        int length = Tags.getShort(schematic, "Length") & 0xFFFF;
        CompoundTag blocksContainer = Tags.getCompound(schematic, "Blocks");
        CompoundTag paletteNbt = Tags.getCompound(blocksContainer, "Palette");
        byte[] blockData = Tags.getByteArray(blocksContainer, "Data");
        ListTag blockEntitiesList = Tags.getList(blocksContainer, "BlockEntities", Tag.TAG_COMPOUND);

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

        for (String key : Tags.keys(paletteNbt))
        {
            maxIndex = Math.max(maxIndex, Tags.getInt(paletteNbt, key));
        }

        BlockState[] palette = new BlockState[maxIndex + 1];

        for (String key : Tags.keys(paletteNbt))
        {
            int idx = Tags.getInt(paletteNbt, key);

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
            CompoundTag entry = Tags.getCompound(blockEntitiesList, i);
            int[] pos = Tags.getIntArray(entry, "Pos");

            if (pos.length < 3)
            {
                continue;
            }

            BlockPos bp = new BlockPos(pos[0], pos[1], pos[2]);
            CompoundTag tag = Tags.has(entry, "Data", Tag.TAG_COMPOUND)
                ? Tags.getCompound(entry, "Data").copy()
                : entry.copy();

            if (!tag.contains("id") && Tags.has(entry, "Id", Tag.TAG_STRING))
            {
                tag.putString("id", Tags.getString(entry, "Id"));
            }

            blockEntities.put(bp, tag);
        }

        return StructureRenderData.create(id, new Vec3i(width, height, length), blocks, blockEntities);
    }

    private static StructureRenderData parseLitematic(String id, CompoundTag root)
    {
        CompoundTag regions = Tags.getCompound(root, "Regions");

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

        for (String regionName : Tags.keys(regions))
        {
            CompoundTag region = Tags.getCompound(regions, regionName);
            CompoundTag posNbt = Tags.getCompound(region, "Position");
            CompoundTag sizeNbt = Tags.getCompound(region, "Size");
            int rx = Tags.getInt(posNbt, "x");
            int ry = Tags.getInt(posNbt, "y");
            int rz = Tags.getInt(posNbt, "z");
            int sx = Tags.getInt(sizeNbt, "x");
            int sy = Tags.getInt(sizeNbt, "y");
            int sz = Tags.getInt(sizeNbt, "z");

            int absX = Math.abs(sx);
            int absY = Math.abs(sy);
            int absZ = Math.abs(sz);
            int baseX = sx < 0 ? rx + sx + 1 : rx;
            int baseY = sy < 0 ? ry + sy + 1 : ry;
            int baseZ = sz < 0 ? rz + sz + 1 : rz;

            ListTag paletteNbt = Tags.getList(region, "BlockStatePalette", Tag.TAG_COMPOUND);
            BlockState[] palette = new BlockState[paletteNbt.size()];

            for (int i = 0; i < palette.length; i++)
            {
                palette[i] = NbtUtils.readBlockState(GameRegistries.blocks(), Tags.getCompound(paletteNbt, i));
            }

            long[] states = Tags.getLongArray(region, "BlockStates");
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

            ListTag tileEntities = Tags.getList(region, "TileEntities", Tag.TAG_COMPOUND);

            for (int i = 0; i < tileEntities.size(); i++)
            {
                CompoundTag te = Tags.getCompound(tileEntities, i);
                BlockPos bp = new BlockPos(baseX + Tags.getInt(te, "x"), baseY + Tags.getInt(te, "y"), baseZ + Tags.getInt(te, "z"));

                rawBlockEntities.put(bp, te.copy());
            }

            ListTag entities = Tags.getList(region, "Entities", Tag.TAG_COMPOUND);

            for (int i = 0; i < entities.size(); i++)
            {
                CompoundTag ent = Tags.getCompound(entities, i);
                ListTag posList = Tags.getList(ent, "Pos", Tag.TAG_DOUBLE);

                if (posList.size() >= 3)
                {
                    rawEntities.add(new StructureRenderData.EntityEntry(
                        new Vec3(baseX + Tags.getDouble(posList, 0), baseY + Tags.getDouble(posList, 1), baseZ + Tags.getDouble(posList, 2)),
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
