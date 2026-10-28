import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.FilmProjectArchive;
import mchorse.bbs_mod.film.project.ProjectImport;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import mchorse.bbs_mod.resources.packs.InternalAssetsSourcePack;
import mchorse.bbs_mod.ui.film.project.ProviderProjectAssets;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/** Exercises the client resource provider without changing user assets or projects. */
public final class FilmProjectAssetsClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null) return;
                this.tested = true;
                try
                {
                    this.check();
                    System.out.println("PASS: bundled Alex export/import, external override, transitive bundled dependency and missing asset failure");
                }
                catch (Throwable error)
                {
                    System.err.println("FAIL: film project assets");
                    error.printStackTrace();
                }
                client.scheduleStop();
            }));
    }

    private void check() throws Exception
    {
        Path root = Files.createTempDirectory("bbs-project-assets-check-");
        try
        {
            Path assets = Files.createDirectory(root.resolve("assets"));
            AssetProvider provider = new AssetProvider();
            provider.register(new ExternalAssetsSourcePack(Link.ASSETS, assets.toFile()));
            provider.register(new InternalAssetsSourcePack());
            ProviderProjectAssets source = new ProviderProjectAssets(provider, assets);
            String texture = "models/player/alex/alex.png";
            MapType film = DataParser.parse("{\"model\":\"player/alex\",\"texture\":\"assets:models/player/alex/alex.png\"}").asMap();
            Path archive = root.resolve("alex.bbsproject");
            FilmProjectArchive.write(archive, film, source, "alex");
            try (ZipFile zip = new ZipFile(archive.toFile()))
            {
                require(zip.getEntry("assets/" + texture) != null, "Bundled texture was omitted");
                require(zip.getEntry("assets/models/player/alex/config.json") != null, "Bundled model was omitted");
            }
            Path target = Files.createDirectory(root.resolve("target"));
            try (ProjectImport project = FilmProjectArchive.read(archive))
            {
                MapType imported = project.install(target, "alex");
                String path = imported.getString("texture").substring(7);
                require(Files.size(target.resolve(path)) > 0L, "Bundled texture was not installed");
            }
            Files.createDirectories(assets.resolve("particles"));
            MapType particleData = new MapType();
            particleData.putString("texture", "../models/player/alex/alex.png");
            particleData.putString("initialize", "query.head_yaw=90\nquery.head_pitch=0\njoystick.l_x = 1\njoystick.l_y = -1\n");
            Files.writeString(assets.resolve("particles/check.json"), DataToString.toString(particleData, true));
            MapType particle = DataParser.parse("{\"effect\":\"check\"}").asMap();
            FilmProjectArchive.write(root.resolve("particle.bbsproject"), particle, source, "particle");
            try (ZipFile zip = new ZipFile(root.resolve("particle.bbsproject").toFile()))
            {
                require(zip.getEntry("assets/" + texture) != null, "Relative bundled dependency was omitted");
            }
            Files.createDirectories(assets.resolve(texture).getParent());
            byte[] override = new byte[] {1, 2, 3};
            Files.write(assets.resolve(texture), override);
            FilmProjectArchive.write(root.resolve("override.bbsproject"), film, source, "override");
            try (ZipFile zip = new ZipFile(root.resolve("override.bbsproject").toFile()))
            {
                require(Arrays.equals(zip.getInputStream(zip.getEntry("assets/" + texture)).readAllBytes(), override), "Bundled texture overrode external asset");
            }
            film.putString("texture", "assets:textures/nonexistent-project-check.png");
            try
            {
                FilmProjectArchive.write(root.resolve("missing.bbsproject"), film, source, "missing");
                throw new AssertionError("Missing dependency was accepted");
            }
            catch (IOException expected) {}
        }
        finally
        {
            try (Stream<Path> files = Files.walk(root))
            {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }
}
