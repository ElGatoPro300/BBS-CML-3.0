package mchorse.bbs_mod.models.scene;

import mchorse.bbs_mod.models.blockbench.BlockbenchDocument;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.gltf.GltfSceneReader;
import mchorse.bbs_mod.models.mineimator.MineimatorObjectState;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/** Collects source dependencies before copying; preserves relative paths and never overwrites an existing model. */
public record SceneImportPlan(Path source, Path commonRoot, Set<Path> files)
{
    public static boolean supports(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);

        return lower.endsWith(".gltf") || lower.endsWith(".glb") || lower.endsWith(".fbx") || lower.endsWith(".mimodel") || lower.endsWith(".miobject") || lower.endsWith(".bbmodel") || lower.endsWith(".bbs.json");
    }

    public static SceneImportPlan collect(Path file) throws IOException
    {
        Path source = file.toAbsolutePath().normalize();
        Set<Path> files = new LinkedHashSet<>();
        files.add(source);
        SceneResources resources = name ->
        {
            Path dependency = source.getParent().resolve(name).normalize();
            byte[] bytes = Files.readAllBytes(dependency);
            files.add(dependency);
            return bytes;
        };
        byte[] bytes = Files.readAllBytes(source);
        String name = source.getFileName().toString().toLowerCase(Locale.ROOT);

        if (name.endsWith(".mimodel") || name.endsWith(".miobject"))
        {
            String modelDirectory = "";
            if (name.endsWith(".miobject"))
            {
                String modelFile = MineimatorObjectState.modelFile(bytes).replace('\\', '/');
                if (modelFile.isEmpty()) throw new IOException("Mine-imator object has no model resource");
                bytes = resources.read(modelFile);
                int slash = modelFile.lastIndexOf('/');
                if (slash >= 0) modelDirectory = modelFile.substring(0,slash+1);
            }
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (json.has("texture"))
            {
                String texture = json.get("texture").getAsString().replace('\\', '/');
                try { resources.read(modelDirectory+texture); }
                catch (IOException missing) { resources.read(modelDirectory+texture.substring(texture.lastIndexOf('/') + 1)); }
            }
        }
        else if (name.endsWith(".bbmodel"))
        {
            for (BlockbenchDocument.Texture texture : BlockbenchDocument.read(bytes).textures)
            {
                Path image = texture.image() == null ? source.resolveSibling(Path.of(texture.name()).getFileName()) : null;

                if (image != null && Files.isRegularFile(image)) files.add(image);
            }
        }
        else if (name.endsWith(".fbx")) FbxSceneReader.read(bytes, resources);
        else if (name.endsWith(".bbs.json") && isCubic(bytes))
        {
            try (Stream<Path> siblings = Files.list(source.getParent()))
            {
                siblings.filter(Files::isRegularFile).filter(path -> path.getFileName().toString().endsWith(".png") || path.getFileName().toString().endsWith(".animation.json")).forEach(files::add);
            }
        }
        else GltfSceneReader.read(bytes, resources);

        for (Path image : Set.copyOf(files))
        {
            String imageName = image.getFileName().toString();
            if (!imageName.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
            String stem = imageName.substring(0, imageName.length() - 4);
            for (String suffix : new String[] {"_n.png", "_s.png", "_e.png"})
            {
                Path companion = image.resolveSibling(stem + suffix);
                if (Files.isRegularFile(companion)) files.add(companion);
            }
        }
        Path common = source.getParent();

        for (Path dependency : files)
        {
            while (!dependency.startsWith(common))
            {
                common = common.getParent();
                if (common == null) throw new IOException("Model dependencies are on different file systems");
            }
        }

        return new SceneImportPlan(source, common, Set.copyOf(files));
    }

    private static boolean isCubic(byte[] bytes)
    {
        JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();

        return !json.has("format") || !json.get("format").getAsString().equals("bbs_snb");
    }

    public Path copyTo(Path models) throws IOException
    {
        Files.createDirectories(models);
        String filename = this.source.getFileName().toString();
        String stem = filename.endsWith(".bbs.json") ? filename.substring(0, filename.length() - 9) : filename.substring(0, filename.lastIndexOf('.'));
        if (stem.isBlank()) stem = "model";
        Path destination = models.resolve(stem);
        int suffix = 2;
        while (Files.exists(destination)) destination = models.resolve(stem + "_" + suffix++);
        Files.createDirectory(destination);

        for (Path sourceFile : this.files)
        {
            Path target = destination.resolve(this.commonRoot.relativize(sourceFile));
            Files.createDirectories(target.getParent());
            Files.copy(sourceFile, target);
        }

        return destination.resolve(this.commonRoot.relativize(this.source));
    }
}
