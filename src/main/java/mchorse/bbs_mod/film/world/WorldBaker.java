package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Turns the cameras and replay positions of a film plus a frozen world into the bundle that goes in the project. */
public final class WorldBaker
{
    public static final int SECTION_VERSION = 1;

    /* Share of the columns in front of the cameras that may be missing before the world counts as incomplete. */
    private static final double UNLOADED_LIMIT = 0.05;

    private WorldBaker()
    {}

    /** What the world is: where it was read and how the schematic is stamped. */
    public record Source(String dimension, int dataVersion, String name, long date)
    {}

    public record Result(WorldBundle bundle, List<String> warnings)
    {}

    public static Result bake(BlockSnapshot snapshot, List<CameraSample> samples, List<ReplayAnchors.Anchor> anchors,
        WorldExportSettings settings, double aspect, Source source) throws IOException
    {
        List<String> warnings = new ArrayList<>();

        if (samples.isEmpty())
        {
            warnings.add("no_camera");

            return new Result(null, warnings);
        }

        VisibilityScanner scanner = new VisibilityScanner(snapshot, settings.maxDistance.get(), aspect);
        PackedBlockSet visible = new PackedBlockSet();

        scanner.scan(samples, visible);

        for (ReplayAnchors.Anchor anchor : anchors)
        {
            scanner.addAround(anchor.x(), anchor.y(), anchor.z(), settings.padding.get(), visible);
        }

        long considered = Math.max(1L, scanner.getConsideredColumns());

        if (scanner.getMissingColumns() > considered * UNLOADED_LIMIT)
        {
            warnings.add("incomplete_world");
        }

        if (visible.size() == 0)
        {
            warnings.add("empty");

            return new Result(null, warnings);
        }

        long[] positions = visible.sortedByDistance();
        boolean truncated = positions.length > settings.maxBlocks.get();

        if (truncated)
        {
            positions = Arrays.copyOf(positions, settings.maxBlocks.get());
            warnings.add("truncated");
        }

        int[] pivot = pivot(settings, samples, anchors);

        int[] corner = SpongeSchematicWriter.minCorner(positions);
        int[] offset = {corner[0] - pivot[0], corner[1] - pivot[1], corner[2] - pivot[2]};
        SpongeSchematicWriter.Result written = SpongeSchematicWriter.write(snapshot, positions, offset, source.dataVersion(), source.name(), source.date());

        MapType section = section(written, pivot, offset, settings, samples, aspect, source, truncated, scanner.getMissingColumns(), warnings);

        return new Result(new WorldBundle(WorldBundle.SCHEMATIC_PATH, written.bytes(), section), warnings);
    }

    /** The load point: the block under the first replay, else under the first camera; or the one the film sets. */
    static int[] pivot(WorldExportSettings settings, List<CameraSample> samples, List<ReplayAnchors.Anchor> anchors)
    {
        if (settings.customPivot.get())
        {
            return new int[] {settings.pivotX.get(), settings.pivotY.get(), settings.pivotZ.get()};
        }

        if (!anchors.isEmpty())
        {
            ReplayAnchors.Anchor first = anchors.get(0);

            return new int[] {(int) Math.floor(first.x()), (int) Math.floor(first.y()) - 1, (int) Math.floor(first.z())};
        }

        CameraSample first = samples.get(0);

        return new int[] {(int) Math.floor(first.x()), (int) Math.floor(first.y()) - 1, (int) Math.floor(first.z())};
    }

    private static MapType section(SpongeSchematicWriter.Result written, int[] pivot, int[] offset, WorldExportSettings settings,
        List<CameraSample> samples, double aspect, Source source, boolean truncated, long missingColumns, List<String> warnings)
    {
        MapType section = new MapType();
        MapType baked = new MapType();
        MapType axes = new MapType();
        ListType codes = new ListType();

        section.putInt("version", SECTION_VERSION);
        section.putString("schematic", WorldBundle.SCHEMATIC_PATH);
        section.putString("format", "sponge-v3");
        section.putString("dimension", source.dimension());
        section.put("origin", ints(written.minX(), written.minY(), written.minZ()));
        section.put("pivot", ints(pivot[0], pivot[1], pivot[2]));
        section.put("offset", ints(offset[0], offset[1], offset[2]));
        section.put("size", ints(written.width(), written.height(), written.length()));
        axes.putString("x", "east");
        axes.putString("y", "up");
        axes.putString("z", "south");
        section.put("axes", axes);
        section.putInt("rotation", 0);
        section.putBool("visibleOnly", true);
        section.putInt("blocks", written.blocks());
        section.putBool("truncated", truncated);
        section.putInt("unloadedColumns", (int) missingColumns);

        baked.putInt("samples", samples.size());
        baked.putInt("firstTick", samples.get(0).tick());
        baked.putInt("lastTick", samples.get(samples.size() - 1).tick());
        baked.putInt("maxDistance", settings.maxDistance.get());
        baked.putInt("padding", settings.padding.get());
        baked.putInt("sampleInterval", settings.sampleInterval.get());
        baked.putDouble("aspect", aspect);
        section.put("bakedFromCamera", baked);

        for (String warning : warnings)
        {
            codes.add(new StringType(warning));
        }

        section.put("warnings", codes);

        return section;
    }

    private static ListType ints(int x, int y, int z)
    {
        ListType list = new ListType();

        list.add(new IntType(x));
        list.add(new IntType(y));
        list.add(new IntType(z));

        return list;
    }
}
