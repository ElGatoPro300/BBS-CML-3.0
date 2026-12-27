import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.FilmProjectArchive;
import mchorse.bbs_mod.film.project.ProjectDependencies;
import mchorse.bbs_mod.film.project.ProjectImport;
import mchorse.bbs_mod.film.project.ProjectPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Real archive round trips in temporary folders, never user project directories. */
public final class FilmProjectCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception
    {
        Path root = Files.createTempDirectory("bbs-project-check-");
        Path assets = Files.createDirectories(root.resolve("assets"));
        Files.createDirectories(assets.resolve("models/hero"));
        Files.createDirectories(assets.resolve("textures"));
        Files.createDirectories(assets.resolve("particles"));
        Files.writeString(assets.resolve("textures/hero.png"), "fixture image");
        String expression = "query.head_yaw=90\nquery.head_pitch=0\njoystick.l_x = 1\njoystick.l_y = -1\n";
        MapType model = new MapType();
        model.putString("texture", "assets:textures/hero.png");
        model.putString("initialize", expression);
        model.putString("other_text", "value < 2 ? \"yes\" : \"no\"");
        Files.writeString(assets.resolve("models/hero/model.json"), DataToString.toString(model, true));
        Files.writeString(assets.resolve("particles/spark.json"), "{\"texture\":\"../textures/hero.png\"}");
        MapType film = DataParser.parse("{\"model\":\"hero\",\"effect\":\"spark\",\"resolution\":{\"width\":1920,\"height\":804},\"thumbnail\":\"fixture\",\"contributors\":[{\"uuid\":\"fixture\",\"ticks\":100}]} ").asMap();
        Path archive = root.resolve("first.bbsproject");
        FilmProjectArchive.write(archive, film, assets, "fixture");
        Path target = Files.createDirectories(root.resolve("target"));
        MapType imported;
        try (ProjectImport staged = FilmProjectArchive.read(archive))
        {
            imported = staged.install(target, "first");
            require(imported.getString("model").equals("imported_projects/first/hero"), "Model reference was not relocated");
            require(imported.getString("effect").equals("imported_projects/first/spark"), "Particle reference was not relocated");
            require(imported.getMap("resolution").getInt("height") == 804 && imported.getString("thumbnail").equals("fixture"), "Film metadata was lost");
            Path particle = target.resolve("particles/imported_projects/first/spark.json");
            String texture = DataParser.parse(Files.readString(particle)).asMap().getString("texture");
            require(particle.getParent().resolve(texture).normalize().equals(target.resolve("textures/imported_projects/first/hero.png")), "Relative dependency was not rewritten");
            MapType importedModel = DataParser.parse(Files.readString(target.resolve("models/imported_projects/first/hero/model.json"))).asMap();
            require(importedModel.getString("initialize").equals(expression), "Multiline expression was changed during import");
            require(importedModel.getString("other_text").equals(model.getString("other_text")), "Non-path text was changed during import");
            staged.commit();
        }
        FilmProjectArchive.write(root.resolve("second.bbsproject"), imported, target, "second");
        try (ProjectImport staged = FilmProjectArchive.read(root.resolve("second.bbsproject")))
        {
            MapType second = staged.install(target, "second");
            require(second.getString("model").contains("second"), "Re-export lost imported model assets");
        }
        require(!Files.exists(target.resolve("models/imported_projects/second/imported_projects/first/hero/model.json")), "Abandoned import did not roll back");
        try (ProjectImport staged = FilmProjectArchive.read(archive))
        {
            try
            {
                staged.install(target, "first");
                throw new AssertionError("Collision was accepted");
            }
            catch (IOException expected) {}
        }
        require(Files.readString(target.resolve("textures/imported_projects/first/hero.png")).equals("fixture image"), "Collision overwrote an existing asset");
        for (String bad : new String[] {"../escape", "assets/../escape", "assets/C:/escape", "assets\\escape"})
        {
            Path invalid = root.resolve("invalid.bbsproject");
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(invalid)))
            {
                zip.putNextEntry(new ZipEntry(bad));
                zip.write(1);
                zip.closeEntry();
            }
            try (ProjectImport ignored = FilmProjectArchive.read(invalid))
            {
                throw new AssertionError("Unsafe archive path was accepted: " + bad);
            }
            catch (IOException expected) {}
        }
        try
        {
            ProjectPaths.resolve(assets, "../escape");
            throw new AssertionError("Outside dependency was accepted");
        }
        catch (IOException expected) {}
        film.putString("texture", "assets:textures/missing.png");
        film.putString("font", "Nowhere");
        film.putString("structure", "assets:../escape");
        require(FilmProjectArchive.write(root.resolve("missing.bbsproject"), film, assets, "fixture").equals(List.of("Nowhere", "structures/../escape.nbt", "textures/missing.png")),
            "Missing files were not reported");
        checkReferences(root);
        System.out.println("PASS: archive round trip, metadata, transitive references, re-export, rollback, collisions, unsafe paths, missing files and every kind of reference");
    }

    /** Every kind of reference of a film, fixed and in keyframes: exported, imported in both modes and exported again. */
    private static void checkReferences(Path root) throws Exception
    {
        Path assets = root.resolve("all");
        List<String> files = List.of("structures/house.nbt", "structures/a/tower.schem", "fonts/Comic.TTF", "fonts/Track.otf", "models/hero/model.bbs", "models/set/villain/model.bbs",
            "models/arm/model.bbs", "particles/spark.json", "particles/smoke/dark.json", "textures/t.png", "textures/t_n.png", "textures/t_s.png", "textures/t.png.mcmeta", "textures/t_s.png.mcmeta",
            "textures/skins/one.png", "audio/a.wav");
        for (String file : files)
        {
            Files.createDirectories(assets.resolve(file).getParent());
            Files.writeString(assets.resolve(file), "{}");
        }
        Files.writeString(assets.resolve("textures/unused.png"), "{}");
        Files.writeString(assets.resolve("fonts/Unused.ttf"), "{}");
        MapType film = DataParser.parse("""
            {
                "form": {"model": "hero", "texture": [{"path": "assets:textures/t.png"}], "font": "comic", "structure": "assets:house", "name": "hero"},
                "game": {"structure": "minecraft:igloo/top", "font": "minecraft:alt", "effect": "minecraft:flame"},
                "properties": {
                    "0/1/model": {"type": "string", "keyframes": [{"tick": 0, "value": "set/villain"}, {"tick": 5, "value": "hero"}]},
                    "structure": {"type": "string", "keyframes": [{"tick": 0, "value": "assets:a/tower.schem"}]},
                    "texture": {"type": "link", "keyframes": [{"tick": 0, "value": "assets:textures/skins"}]},
                    "name": {"type": "string", "keyframes": [{"tick": 0, "value": "hero"}]}
                },
                "hand": {"model": {"type": "string", "keyframes": [{"tick": 0, "value": "arm"}]}},
                "subtitle": {"font": {"value": "Comic", "font": {"type": "string", "keyframes": [{"tick": 0, "value": "Track"}]}}, "text": {"value": "hero"}},
                "particles": [{"effect": "spark"}, {"effect": "smoke/dark"}],
                "audio": "assets:audio/a.wav"
            }
            """).asMap();
        MapType original = (MapType) film.copy();
        Path archive = root.resolve("all.bbsproject");
        require(FilmProjectArchive.write(archive, film, assets, "all").isEmpty(), "Files that exist were reported as missing");
        require(film.equals(original), "The export changed the film");
        require(new ProjectDependencies(assets).collect(film).equals(Set.copyOf(files)), "The project does not have exactly the files of the film");

        Path same = Files.createDirectories(root.resolve("same"));
        try (ProjectImport staged = FilmProjectArchive.read(archive))
        {
            require(staged.install(same, "ns", true).equals(original), "The original paths mode changed the film");
            staged.commit();
        }
        for (String file : files) require(Files.exists(same.resolve(file)), "The original paths mode lost " + file);

        Path target = Files.createDirectories(root.resolve("safe"));
        MapType safe;
        try (ProjectImport staged = FilmProjectArchive.read(archive))
        {
            safe = staged.install(target, "ns");
            staged.commit();
        }
        MapType form = safe.getMap("form");
        MapType tracks = safe.getMap("properties");
        require(form.getString("font").equals("ns_Comic") && Files.exists(target.resolve("fonts/ns_Comic.TTF")), "Font was not relocated");
        require(form.getString("structure").equals("assets:imported_projects/ns/house"), "Structure was not relocated");
        require(form.getString("name").equals("hero"), "The name of a form was taken as a reference");
        require(value(tracks, "0/1/model", 0).equals("imported_projects/ns/set/villain") && value(tracks, "0/1/model", 1).equals("imported_projects/ns/hero"), "Models in keyframes were not relocated");
        require(value(tracks, "structure", 0).equals("assets:imported_projects/ns/a/tower.schem"), "Structures in keyframes were not relocated");
        require(value(tracks, "texture", 0).equals("assets:textures/imported_projects/ns/skins"), "The link to a folder was not relocated");
        require(value(tracks, "name", 0).equals("hero"), "The name track was taken as a reference");
        require(value(safe.getMap("hand"), "model", 0).equals("imported_projects/ns/arm"), "The model of the hand was not relocated");
        require(safe.getMap("subtitle").getMap("font").getString("value").equals("ns_Comic") && value(safe.getMap("subtitle").getMap("font"), "font", 0).equals("ns_Track"), "The font of a subtitle was not relocated");
        require(safe.getMap("subtitle").getMap("text").getString("value").equals("hero"), "The text of a subtitle was changed");
        require(safe.get("game").equals(film.get("game")), "References of the game were changed");
        require(Files.exists(target.resolve("textures/imported_projects/ns/t_n.png")) && Files.exists(target.resolve("textures/imported_projects/ns/t.png.mcmeta")), "The companions of a texture were lost");
        require(new ProjectDependencies(target).collect(safe).size() == files.size(), "Exporting an imported film again loses files");
    }

    private static String value(MapType owner, String track, int keyframe)
    {
        return owner.getMap(track).getList("keyframes").getMap(keyframe).getString("value");
    }
}
