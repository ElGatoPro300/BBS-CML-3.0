import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.FilmProjectArchive;
import mchorse.bbs_mod.film.project.ProjectAssetSource;
import mchorse.bbs_mod.film.project.ProjectImport;
import mchorse.bbs_mod.film.world.BlockSnapshot;
import mchorse.bbs_mod.film.world.CameraSample;
import mchorse.bbs_mod.film.world.CameraSampler;
import mchorse.bbs_mod.film.world.PackedBlockSet;
import mchorse.bbs_mod.film.world.ReplayAnchors;
import mchorse.bbs_mod.film.world.VisibilityScanner;
import mchorse.bbs_mod.film.world.WorldBaker;
import mchorse.bbs_mod.film.world.WorldBundle;
import mchorse.bbs_mod.film.world.WorldExportSettings;
import mchorse.bbs_mod.utils.clips.Clips;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipFile;

/** The visibility, the schematic and the archive of a baked world; no game, no world: a synthetic block grid. */
public final class WorldExportCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    /** A flat floor of stone at y=0, a wall at z=-10 with a block hidden behind it and one buried under the floor. */
    private static BlockSnapshot scene(boolean glassInFront)
    {
        BlockSnapshot snapshot = new BlockSnapshot();
        int stone = snapshot.addState("minecraft:stone", true);
        int glass = snapshot.addState("minecraft:glass", false);

        for (int sx = -4; sx <= 3; sx++)
        {
            for (int sy = -1; sy <= 1; sy++)
            {
                for (int sz = -4; sz <= 3; sz++)
                {
                    short[] data = new short[4096];
                    boolean any = false;

                    for (int i = 0; i < 4096; i++)
                    {
                        int x = sx * 16 + (i & 15);
                        int z = sz * 16 + ((i >> 4) & 15);
                        int y = sy * 16 + (i >> 8);
                        boolean floor = y <= 0;
                        boolean wall = z == -10 && x >= -10 && x <= 10 && y >= 1 && y <= 8;
                        boolean behind = z == -12 && x == 0 && y == 1;
                        boolean pane = glassInFront && z == -5 && x == 0 && y == 2;

                        if (pane) { data[i] = (short) glass; any = true; }
                        else if (floor || wall || behind) { data[i] = (short) stone; any = true; }
                    }

                    snapshot.putSection(sx, sy, sz, any ? data : null);
                }
            }
        }

        return snapshot;
    }

    /** The same floor and wall, plus torches and a roof, to test what lights and shades the visible blocks. */
    private static BlockSnapshot lit(boolean torchNear, boolean torchFar, boolean roof, boolean torchBehindCamera)
    {
        BlockSnapshot snapshot = new BlockSnapshot();
        int stone = snapshot.addState("minecraft:stone", true);
        int torch = snapshot.addState("minecraft:torch", false, 14);

        for (int sx = -4; sx <= 3; sx++)
        {
            for (int sy = -1; sy <= 1; sy++)
            {
                for (int sz = -4; sz <= 3; sz++)
                {
                    short[] data = new short[4096];

                    for (int i = 0; i < 4096; i++)
                    {
                        int x = sx * 16 + (i & 15);
                        int z = sz * 16 + ((i >> 4) & 15);
                        int y = sy * 16 + (i >> 8);

                        if (y <= 0 || (z == -10 && x >= -10 && x <= 10 && y >= 1 && y <= 8) || (roof && x == 0 && z == -3 && y == 12))
                        {
                            data[i] = (short) stone;
                        }
                        else if ((torchNear && x == 0 && y == 5 && z == -12) || (torchFar && x == 0 && y == 5 && z == -30)
                            || (torchBehindCamera && x == 0 && y == 1 && z == -6))
                        {
                            data[i] = (short) torch;
                        }
                    }

                    snapshot.putSection(sx, sy, sz, data);
                }
            }
        }

        return snapshot;
    }

    private static PackedBlockSet scan(BlockSnapshot snapshot, float yaw, float pitch)
    {
        PackedBlockSet result = new PackedBlockSet();

        new VisibilityScanner(snapshot, 40, 16D / 9D).scan(List.of(new CameraSample(0, 0.5, 2.5, 0.5, yaw, pitch, 0F, 70F)), result);

        return result;
    }

    public static void main(String[] args) throws Exception
    {
        /* Packing keeps negative coordinates and the lowest distance */
        PackedBlockSet set = new PackedBlockSet();
        long key = PackedBlockSet.pack(-123456, -64, 987654);
        require(PackedBlockSet.unpackX(key) == -123456 && PackedBlockSet.unpackY(key) == -64 && PackedBlockSet.unpackZ(key) == 987654, "pack/unpack");
        set.add(key, 9F);
        set.add(key, 3F);
        set.add(PackedBlockSet.pack(1, 2, 3), 1F);
        for (int i = 0; i < 5000; i++) set.add(PackedBlockSet.pack(i, 70, -i), i + 10F);
        require(set.size() == 5002 && set.contains(key), "set size");
        long[] sorted = set.sortedByDistance();
        require(sorted[0] == PackedBlockSet.pack(1, 2, 3) && sorted[1] == key, "order by nearest distance");

        /* Yaw 0 looks at -Z: sees the front of the wall and the floor, not what is behind it or under the floor */
        BlockSnapshot world = scene(false);
        PackedBlockSet forward = scan(world, 0F, 0F);
        require(forward.contains(PackedBlockSet.pack(0, 3, -10)), "the front of the wall must be visible");
        require(forward.contains(PackedBlockSet.pack(0, 0, -3)), "the floor in view must be visible");
        require(!forward.contains(PackedBlockSet.pack(0, 1, -12)), "a block behind the wall must not be visible");
        require(!forward.contains(PackedBlockSet.pack(0, -1, -3)), "a block under the floor must not be visible");
        require(!forward.contains(PackedBlockSet.pack(0, 3, -11)), "the back of the wall must not be visible");
        require(!forward.contains(PackedBlockSet.pack(0, 0, 8)), "the floor behind the camera must not be visible");

        /* Yaw 180 looks at +Z, away from the wall */
        PackedBlockSet backward = scan(world, 180F, 0F);
        require(!backward.contains(PackedBlockSet.pack(0, 3, -10)), "the wall is behind this camera");
        require(backward.contains(PackedBlockSet.pack(0, 0, 8)), "the floor ahead must be visible");

        /* Yaw 90 looks at +X, pitch 90 straight down */
        require(scan(world, 90F, 0F).contains(PackedBlockSet.pack(8, 0, 0)), "yaw 90 looks at +X");
        require(scan(world, 0F, 89F).contains(PackedBlockSet.pack(0, 0, 0)), "positive pitch looks down");
        require(!scan(world, 0F, -60F).contains(PackedBlockSet.pack(0, 0, -3)), "negative pitch looks up, not at the floor");

        /* A see-through block is kept and the wall behind it is still reached */
        PackedBlockSet glass = scan(scene(true), 0F, 0F);
        require(glass.contains(PackedBlockSet.pack(0, 2, -5)) && glass.contains(PackedBlockSet.pack(0, 3, -10)), "glass does not hide the wall");

        /* Unloaded chunks are counted, never guessed */
        BlockSnapshot partial = new BlockSnapshot();
        partial.putSection(0, 0, 0, null);
        VisibilityScanner partialScanner = new VisibilityScanner(partial, 20, 1.0);
        partialScanner.scan(new CameraSample(0, 1, 1, 1, 0F, 0F, 0F, 60F), new PackedBlockSet());
        require(partialScanner.getMissingColumns() > 0 && partialScanner.getConsideredColumns() > partialScanner.getMissingColumns() - 1, "unloaded sections not counted");

        /* Around a point only the exposed blocks are kept */
        PackedBlockSet around = new PackedBlockSet();
        new VisibilityScanner(world, 40, 1.0).addAround(0.5, 1.0, 0.5, 2, around);
        require(around.contains(PackedBlockSet.pack(0, 0, 0)) && !around.contains(PackedBlockSet.pack(0, -1, 0)), "padding keeps the surface, not the inside");

        /* Camera track: two clips, a cut between them */
        Clips track = new Clips("camera", null);
        IdleClip first = new IdleClip();
        first.tick.set(0);
        first.duration.set(10);
        first.position.get().point.set(1, 5, 2);
        first.position.get().angle.set(45F, 10F, 0F, 80F);
        IdleClip second = new IdleClip();
        second.tick.set(10);
        second.duration.set(10);
        second.position.get().point.set(100, 6, 100);
        track.addClip(first);
        track.addClip(second);
        List<CameraSample> samples = CameraSampler.sample(track, 5);
        require(samples.size() >= 4 && samples.get(0).x() == 1 && samples.get(0).fov() == 80F, "camera sampling");
        require(samples.stream().anyMatch(s -> s.tick() == 10 && s.x() == 100), "the cut is sampled");
        require(samples.stream().noneMatch(s -> s.tick() > 19), "nothing past the last clip");

        /* Whole bake */
        WorldExportSettings settings = new WorldExportSettings();
        settings.enabled.set(true);
        settings.maxDistance.set(40);
        List<CameraSample> view = List.of(new CameraSample(0, 0.5, 2.5, 0.5, 0F, 0F, 0F, 70F), new CameraSample(5, 0.5, 2.5, 0.5, 20F, 5F, 0F, 70F));
        List<ReplayAnchors.Anchor> actors = List.of(new ReplayAnchors.Anchor(0.5, 1.0, 0.5));
        WorldBaker.Source source = new WorldBaker.Source("minecraft:overworld", 3955, "check", 0L);
        WorldBaker.Result baked = WorldBaker.bake(world, view, actors, settings, 16D / 9D, source);
        require(baked.bundle() != null && baked.warnings().isEmpty(), "bake warnings: " + baked.warnings());
        MapType section = baked.bundle().section();
        require(section.getList("pivot").get(0).asNumeric().intValue() == 0 && section.getList("pivot").get(1).asNumeric().intValue() == 0, "pivot is the block under the first replay");

        /* Read the schematic back with an independent minimal NBT reader */
        Map<String, Object> schem = readNbt(baked.bundle().schematic());
        Map<String, Object> inner = cast(schem.get("Schematic"));
        require(((Integer) inner.get("Version")) == 3 && ((Integer) inner.get("DataVersion")) == 3955, "version fields");
        int w = (Short) inner.get("Width"), h = (Short) inner.get("Height"), l = (Short) inner.get("Length");
        int[] offset = (int[]) inner.get("Offset");
        int minX = offset[0] + 0, minY = offset[1] + 0, minZ = offset[2] + 0; /* pivot is (0,0,0) here */
        require(section.getList("origin").get(0).asNumeric().intValue() == minX && section.getList("origin").get(2).asNumeric().intValue() == minZ, "Offset = origin - pivot");
        Map<String, Object> blocks = cast(inner.get("Blocks"));
        Map<String, Object> palette = cast(blocks.get("Palette"));
        require(palette.containsKey("minecraft:air") && palette.get("minecraft:air").equals(0) && palette.containsKey("minecraft:stone"), "palette");
        int[] data = varints((byte[]) blocks.get("Data"), w * h * l);
        int stoneIndex = (Integer) palette.get("minecraft:stone");
        int solid = 0;
        for (int value : data) if (value == stoneIndex) solid++;
        require(solid == section.getInt("blocks"), "block count matches the manifest: " + solid + " vs " + section.getInt("blocks"));
        int wallFront = ((3 - minY) * l + (-10 - minZ)) * w + (0 - minX);
        require(data[wallFront] == stoneIndex, "the visible wall block is in the schematic at the right place");
        int behind = ((1 - minY) * l + (-12 - minZ)) * w + (0 - minX);
        require(minZ > -12 || data[behind] == 0, "the hidden block is not in the schematic");
        require(solid < 20000, "far fewer blocks than the " + (21 * 8 + 128 * 128) + "+ of the whole scene: " + solid);

        /* Grazing surfaces must not be undersampled: an open floor seen from 2.5 blocks up fills its whole visible area */
        PackedBlockSet openFloor = scan(world, 180F, 20F);
        require(openFloor.size() > 1200, "the open floor is mostly found: " + openFloor.size());

        /* A cap drops the farthest and says so */
        settings.maxBlocks.set(1000);
        List<CameraSample> open = List.of(new CameraSample(0, 0.5, 2.5, 0.5, 180F, 20F, 0F, 70F));
        WorldBaker.Result capped = WorldBaker.bake(world, open, actors, settings, 16D / 9D, source);
        require(capped.warnings().contains("truncated") && capped.bundle().section().getInt("blocks") == 1000, "the block cap is applied and reported");
        settings.maxBlocks.set(1_000_000);

        /* No camera pose: nothing is written */
        require(WorldBaker.bake(world, List.of(), actors, settings, 1.0, source).bundle() == null, "no camera, no world");

        /* Light and shade: what is not seen but changes how the visible blocks look */
        WorldExportSettings lightSettings = new WorldExportSettings();
        lightSettings.maxDistance.set(40);
        lightSettings.padding.set(0);
        BlockSnapshot lights = lit(true, true, true, false);
        List<CameraSample> front = List.of(new CameraSample(0, 0.5, 2.5, 0.5, 0F, 0F, 0F, 70F));
        PackedBlockSet seenOnly = new PackedBlockSet();
        new VisibilityScanner(lights, 40, 16D / 9D).scan(front, seenOnly);
        long near = PackedBlockSet.pack(0, 5, -12);
        long far = PackedBlockSet.pack(0, 5, -30);
        long roofBlock = PackedBlockSet.pack(0, 12, -3);
        require(!seenOnly.contains(near) && !seenOnly.contains(far) && !seenOnly.contains(roofBlock), "torches and roof are not seen by the camera");
        require(seenOnly.contains(PackedBlockSet.pack(0, 8, -10)), "the top of the wall, which the near torch lights over the edge, is seen");
        WorldBaker.Result litBake = WorldBaker.bake(lights, front, List.of(), lightSettings, 16D / 9D, source);
        MapType stats = litBake.bundle().section().getMap("stats");
        require(stats.getInt("visible") == seenOnly.size(), "visible count: " + stats.getInt("visible") + " vs " + seenOnly.size());
        require(stats.getInt("lightSources") == 1, "only the torch within reach is kept: " + stats.getInt("lightSources"));
        require(stats.getInt("occluders") >= 1, "the roof over a visible block is kept");
        require(litBake.bundle().section().getInt("blocks") == stats.getInt("visible") + stats.getInt("lightSources") + stats.getInt("occluders"), "stats add up to blocks");
        Map<String, Object> litInner = cast(readNbt(litBake.bundle().schematic()).get("Schematic"));
        Map<String, Object> litBlocks = cast(litInner.get("Blocks"));
        Map<String, Object> litPalette = cast(litBlocks.get("Palette"));
        require(litPalette.containsKey("minecraft:torch"), "a torch is in the palette");
        int lw = (Short) litInner.get("Width"), lh = (Short) litInner.get("Height"), ll = (Short) litInner.get("Length");
        int[] litOffset = (int[]) litInner.get("Offset");
        int[] litPivot = {litBake.bundle().section().getList("pivot").get(0).asNumeric().intValue(), litBake.bundle().section().getList("pivot").get(1).asNumeric().intValue(), litBake.bundle().section().getList("pivot").get(2).asNumeric().intValue()};
        byte[] categories = (byte[]) cast(litInner.get("Metadata")).get("BBSCategory");
        int[] litData = varints((byte[]) litBlocks.get("Data"), lw * lh * ll);
        int[] counts = new int[4];
        for (byte category : categories) counts[category]++;
        require(counts[1] == stats.getInt("visible") && counts[2] == 1 && counts[3] == stats.getInt("occluders"), "category grid matches the stats");
        require(categories[(((5 - (litOffset[1] + litPivot[1])) * ll) + (-12 - (litOffset[2] + litPivot[2]))) * lw + (0 - (litOffset[0] + litPivot[0]))] == 2, "the near torch is marked as light source");
        require(categories[(((12 - (litOffset[1] + litPivot[1])) * ll) + (-3 - (litOffset[2] + litPivot[2]))) * lw + (0 - (litOffset[0] + litPivot[0]))] == 3, "the roof is marked as occluder");
        require(((int[]) litInner.get("Offset")).length == 3 && litData.length == categories.length, "grids have the same size");

        /* Light that is blocked does not count: a torch behind the wall on the other side, in a closed room */
        BlockSnapshot sealed = lit(false, true, false, false);
        WorldBaker.Result noLight = WorldBaker.bake(sealed, front, List.of(), lightSettings, 16D / 9D, source);
        require(noLight.bundle().section().getMap("stats").getInt("lightSources") == 0, "a torch out of reach (>15) is not kept");

        /* The options turn each part off */
        lightSettings.includeLightSources.set(false);
        require(WorldBaker.bake(lights, front, List.of(), lightSettings, 16D / 9D, source).bundle().section().getMap("stats").getInt("lightSources") == 0, "include_light_sources off");
        lightSettings.includeLightSources.set(true);
        lightSettings.includeOccluders.set(false);
        require(WorldBaker.bake(lights, front, List.of(), lightSettings, 16D / 9D, source).bundle().section().getMap("stats").getInt("occluders") == 0, "include_occluders off");
        lightSettings.includeOccluders.set(true);

        /* With radius 1 light does not leave the emitter's own cell, and the torch is two blocks from the wall */
        lightSettings.lightRadius.set(1);
        require(WorldBaker.bake(lights, front, List.of(), lightSettings, 16D / 9D, source).bundle().section().getMap("stats").getInt("lightSources") == 0, "light_radius is applied");
        lightSettings.lightRadius.set(15);

        /* Priority under the cap: visible first, then lights, then shade, each cut reported by name */
        BlockSnapshot torchBehind = lit(false, false, true, true);
        List<CameraSample> openView = List.of(new CameraSample(0, 0.5, 2.5, 0.5, 180F, 20F, 0F, 70F));
        lightSettings.maxBlocks.set(1_000_000);
        MapType whole = WorldBaker.bake(torchBehind, openView, List.of(), lightSettings, 16D / 9D, source).bundle().section();
        require(whole.getMap("stats").getInt("lightSources") == 1, "a torch torchBehind the camera that lights the floor in view is kept: " + whole.getMap("stats").getInt("lightSources"));
        lightSettings.maxBlocks.set(1000);
        WorldBaker.Result cut = WorldBaker.bake(torchBehind, openView, List.of(), lightSettings, 16D / 9D, source);
        require(cut.warnings().contains("truncated") && cut.warnings().contains("truncated_light_sources"), "each cut has its own warning: " + cut.warnings());
        require(cut.bundle().section().getMap("stats").getInt("visible") == 1000 && cut.bundle().section().getMap("stats").getInt("lightSources") == 0, "visible blocks take the room first");
        lightSettings.maxBlocks.set(whole.getMap("stats").getInt("visible") + 1);
        WorldBaker.Result room = WorldBaker.bake(torchBehind, openView, List.of(), lightSettings, 16D / 9D, source);
        require(room.bundle().section().getMap("stats").getInt("lightSources") == 1 && !room.warnings().contains("truncated_light_sources")
            && (room.warnings().contains("truncated_occluders") || room.bundle().section().getMap("stats").getInt("occluders") == 0), "with room for one more, the light comes before the shade: " + room.warnings());

        /* Archive: the world goes in as a declared asset and is not installed as a game asset */
        Path root = Files.createTempDirectory("bbs-world-check-");
        Path assets = Files.createDirectories(root.resolve("assets"));
        Files.writeString(assets.resolve("a.txt"), "x");
        MapType film = DataParser.parse("{\"thumbnail\":\"fixture\",\"texture\":\"assets:a.txt\"}").asMap();
        Path withWorld = root.resolve("with.bbsproject");
        FilmProjectArchive.write(withWorld, film, ProjectAssetSource.directory(assets), "fixture", baked.bundle());
        try (ZipFile zip = new ZipFile(withWorld.toFile()))
        {
            require(zip.getEntry("assets/world/world.schem") != null && zip.getEntry("film.dat") != null, "archive entries");
            MapType manifest = DataParser.parse(new String(zip.getInputStream(zip.getEntry("manifest.json")).readAllBytes(), "UTF-8")).asMap();
            require(manifest.getString("format").equals("bbs-film-project") && manifest.getInt("version") == 1, "manifest format is unchanged");
            require(manifest.getMap("world").getString("schematic").equals("world/world.schem"), "manifest.world.schematic");
            boolean declared = false;
            for (BaseType path : manifest.getList("assets"))
            {
                declared |= path.asString().equals("world/world.schem");
            }

            require(declared, "an old reader requires the schematic in assets[]");
            System.out.println(DataToString.toString(manifest, true));
        }
        Path target = Files.createDirectories(root.resolve("target"));
        try (ProjectImport staged = FilmProjectArchive.read(withWorld))
        {
            staged.install(target, "w", true);
            require(Files.exists(target.resolve("a.txt")) && !Files.exists(target.resolve("world/world.schem")), "the world is not installed as an asset");
        }

        /* Backward compatibility: a project without world is written and read as before, with no world key */
        Path without = root.resolve("without.bbsproject");
        FilmProjectArchive.write(without, film, assets, "fixture");
        try (ZipFile zip = new ZipFile(without.toFile()))
        {
            MapType manifest = DataParser.parse(new String(zip.getInputStream(zip.getEntry("manifest.json")).readAllBytes(), "UTF-8")).asMap();
            require(!manifest.has("world") && zip.getEntry("assets/world/world.schem") == null, "no world section unless asked");
        }
        try (ProjectImport staged = FilmProjectArchive.read(without)) { staged.install(Files.createDirectories(root.resolve("t2")), "w2"); }

        /* The settings are not saved while untouched, so a film that never used them keeps its document */
        require(settings.isCustomized(), "customised settings are detected");
        require(!new WorldExportSettings().isCustomized(), "default settings are not customised");

        System.out.println("WorldExportCheck OK: " + solid + " blocks, " + baked.bundle().schematic().length + " bytes");
    }

    private static int[] varints(byte[] bytes, int count)
    {
        int[] values = new int[count];
        int index = 0;
        for (int i = 0; i < count; i++)
        {
            int value = 0, shift = 0, b;
            do { b = bytes[index++]; value |= (b & 0x7F) << shift; shift += 7; } while ((b & 0x80) != 0);
            values[i] = value;
        }
        require(index == bytes.length, "all the data is consumed");
        return values;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object value)
    {
        return (Map<String, Object>) value;
    }

    /** Independent minimal NBT reader (compound, int, short, long, string, byte[], int[]) for the check only. */
    private static Map<String, Object> readNbt(byte[] gzip) throws Exception
    {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(gzip))))
        {
            require(in.readByte() == 10, "root is a compound");
            in.readUTF();
            return compound(in);
        }
    }

    private static Map<String, Object> compound(DataInputStream in) throws Exception
    {
        Map<String, Object> map = new HashMap<>();
        while (true)
        {
            int type = in.readByte();
            if (type == 0) return map;
            String name = in.readUTF();
            map.put(name, switch (type)
            {
                case 2 -> in.readShort();
                case 3 -> in.readInt();
                case 4 -> in.readLong();
                case 7 -> { byte[] b = new byte[in.readInt()]; in.readFully(b); yield b; }
                case 8 -> in.readUTF();
                case 10 -> compound(in);
                case 11 -> { int[] a = new int[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readInt(); yield a; }
                default -> throw new AssertionError("unexpected tag " + type);
            });
        }
    }
}
