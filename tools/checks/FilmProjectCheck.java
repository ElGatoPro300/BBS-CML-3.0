import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.FilmProjectArchive;
import mchorse.bbs_mod.film.project.ProjectImport;
import mchorse.bbs_mod.film.project.ProjectPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        try
        {
            FilmProjectArchive.write(root.resolve("missing.bbsproject"), film, assets, "fixture");
            throw new AssertionError("Missing dependency was silently ignored");
        }
        catch (IOException expected) {}
        System.out.println("PASS: archive round trip, metadata, transitive references, re-export, rollback, collisions and unsafe paths");
    }
}
