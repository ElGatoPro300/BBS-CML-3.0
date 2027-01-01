package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.platform.NbtFiles;
import mchorse.bbs_mod.platform.Tags;
import mchorse.bbs_mod.utils.resources.StructureIds;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;

import org.joml.Vector3d;

import com.mojang.serialization.Dynamic;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The sceneries of a project that are files, as structures of this mod. */
final class MineimatorSceneries
{
    private static final String FOLDER = StructureIds.FOLDER + "/";
    private static final String LEGACY = ".schematic";
    /** The first version of the game whose blocks have names instead of numbers. */
    private static final int FLATTENED = 1519;

    /** @param size in blocks (X, depth, height) */
    record Scenery(String id, Vector3d size)
    {}

    private final MineimatorProject project;
    private final MineimatorFiles files;
    private final MineimatorReport report;
    private final Map<String, Scenery> sceneries = new HashMap<>();

    MineimatorSceneries(MineimatorProject project, MineimatorFiles files, MineimatorReport report)
    {
        this.project = project;
        this.files = files;
        this.report = report;
    }

    /** The scenery of a template, or {@code null} when it has none or it cannot be read. */
    Scenery get(JsonObject template)
    {
        String resource = MineimatorProjectReader.string(template, "scenery", "");
        JsonObject data = this.project.resources().get(resource);

        if (data == null)
        {
            return null;
        }

        if (!this.sceneries.containsKey(resource))
        {
            this.sceneries.put(resource, this.read(data));
        }

        return this.sceneries.get(resource);
    }

    Vector3d getSize(JsonObject template)
    {
        Scenery scenery = MineimatorProjectReader.string(template, "type", "").equals("scenery") ? this.get(template) : null;

        return scenery == null ? null : scenery.size;
    }

    private Scenery read(JsonObject data)
    {
        String name = MineimatorProjectReader.string(data, "filename", "");
        String lower = name.toLowerCase(Locale.ROOT);

        if (!lower.endsWith(LEGACY) && !StructureIds.isSupportedFile(lower))
        {
            /* What is taken from a world is not a file of the project. The object itself is what the report names */
            return null;
        }

        Path file = this.files.find(name);

        if (file != null)
        {
            try
            {
                CompoundTag root = NbtFiles.read(file);
                boolean legacy = lower.endsWith(LEGACY);
                CompoundTag structure = legacy ? flatten(root) : root;
                String path = FOLDER + this.files.createName(FOLDER, file.getFileName().toString()) + (legacy ? StructureIds.DEFAULT_EXTENSION : lower.substring(lower.lastIndexOf('.')));

                if (legacy)
                {
                    NbtFiles.write(structure, this.files.create(path));
                }
                else
                {
                    this.files.copy(file, path);
                }

                return new Scenery(StructureIds.assetId(path), getSize(structure));
            }
            catch (IOException | IllegalArgumentException exception)
            {
                /* The same as if it was not there */
            }
        }

        this.report.add(MineimatorReport.Reason.MISSING_FILE, name);

        return null;
    }

    private static Vector3d getSize(CompoundTag root)
    {
        ListTag size = Tags.getList(root, "size", Tag.TAG_INT);

        if (size.size() == 3)
        {
            return new Vector3d(Tags.getInt(size, 0), Tags.getInt(size, 2), Tags.getInt(size, 1));
        }

        CompoundTag schematic = Tags.has(root, "Schematic", Tag.TAG_COMPOUND) ? Tags.getCompound(root, "Schematic") : root;

        if (Tags.has(schematic, "Metadata", Tag.TAG_COMPOUND) && Tags.has(root, "Regions", Tag.TAG_COMPOUND))
        {
            schematic = Tags.getCompound(Tags.getCompound(schematic, "Metadata"), "EnclosingSize");

            return new Vector3d(Tags.getInt(schematic, "x"), Tags.getInt(schematic, "z"), Tags.getInt(schematic, "y"));
        }

        return new Vector3d(Tags.getShort(schematic, "Width") & 0xFFFF, Tags.getShort(schematic, "Length") & 0xFFFF, Tags.getShort(schematic, "Height") & 0xFFFF);
    }

    /** A structure of the game out of a schematic whose blocks are numbers. */
    private static CompoundTag flatten(CompoundTag root)
    {
        int width = Tags.getShort(root, "Width") & 0xFFFF;
        int height = Tags.getShort(root, "Height") & 0xFFFF;
        int length = Tags.getShort(root, "Length") & 0xFFFF;
        byte[] ids = Tags.getByteArray(root, "Blocks");
        byte[] data = Tags.getByteArray(root, "Data");
        byte[] more = Tags.getByteArray(root, "AddBlocks");
        int version = Tags.dataVersion();

        if (ids.length == 0 || (long) width * height * length > ids.length)
        {
            throw new IllegalArgumentException("not_a_schematic");
        }

        Map<Integer, Integer> places = new HashMap<>();
        ListTag palette = new ListTag();
        ListTag blocks = new ListTag();

        for (int i = 0; i < width * height * length; i++)
        {
            int high = i / 2 < more.length ? more[i / 2] >> (i % 2 == 0 ? 0 : 4) & 15 : 0;
            int state = (high << 8 | ids[i] & 255) << 4 | (i < data.length ? data[i] & 15 : 0);

            if (state >> 4 == 0)
            {
                continue;
            }

            int place = places.computeIfAbsent(state, (key) ->
            {
                Dynamic<?> old = BlockStateData.getTag(key);

                palette.add(DataFixers.getDataFixer().update(References.BLOCK_STATE, old.convert(NbtOps.INSTANCE), FLATTENED, version).getValue());

                return palette.size() - 1;
            });
            CompoundTag block = new CompoundTag();

            block.put("pos", createVector(i % width, i / (width * length), i / width % length));
            block.putInt("state", place);
            blocks.add(block);
        }

        CompoundTag structure = new CompoundTag();

        structure.put("size", createVector(width, height, length));
        structure.put("palette", palette);
        structure.put("blocks", blocks);
        structure.put("entities", new ListTag());
        structure.putInt("DataVersion", version);

        return structure;
    }

    private static ListTag createVector(int x, int y, int z)
    {
        ListTag list = new ListTag();

        list.add(IntTag.valueOf(x));
        list.add(IntTag.valueOf(y));
        list.add(IntTag.valueOf(z));

        return list;
    }
}
