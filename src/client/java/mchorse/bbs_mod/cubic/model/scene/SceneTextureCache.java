package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMaterialImages;
import mchorse.bbs_mod.resources.Link;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Content-addressed assets let the existing texture manager own upload, PBR tracking and deletion. */
public final class SceneTextureCache
{
    private SceneTextureCache()
    {}

    public static List<Link> prepare(ModelScene scene) throws IOException
    {
        List<Link> textures = new ArrayList<>();

        for (ModelScene.Material material : scene.materials())
        {
            byte[] base = SceneMaterialImages.baseColor(material);
            byte[] specular = SceneMaterialImages.specular(material);
            String hash;

            try
            {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                digest.update(base);
                if (material.normalImage() != null) digest.update(material.normalImage());
                if (specular != null) digest.update(specular);
                hash = HexFormat.of().formatHex(digest.digest());
            }
            catch (NoSuchAlgorithmException exception)
            {
                throw new IllegalStateException(exception);
            }

            String path = "textures/model_cache/" + hash + "/material";
            write(path + ".png", base);
            if (material.normalImage() != null) write(path + "_n.png", material.normalImage());
            if (specular != null) write(path + "_s.png", specular);
            textures.add(Link.assets(path + ".png"));
        }

        return textures;
    }

    private static void write(String asset, byte[] bytes) throws IOException
    {
        Path path = BBSMod.getAssetsPath(asset).toPath();

        if (!Files.exists(path))
        {
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
        }
    }
}
