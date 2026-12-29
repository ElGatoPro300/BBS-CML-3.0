package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPattern;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPictures;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import javax.imageio.ImageIO;

/** The pictures of the material and of the normals of an object: here they go beside the one of its colors, with a name that says it. */
final class MineimatorMaps
{
    private static final String TEXTURES = "textures/";
    private static final String GAME = "minecraft";
    /** The format of a material that is not LabPBR: smooth, metal and light, one for each color. */
    private static final int SEUS = 1;
    /** The side of the picture of a pattern. */
    private static final int PATTERN = 512;

    private final MineimatorProject project;
    private final MineimatorFiles files;
    private final MineimatorInstallation installation;
    /** The texture with its pictures of each one that asked for them. */
    private final Map<String, Link> dressed = new HashMap<>();

    MineimatorMaps(MineimatorProject project, MineimatorFiles files, MineimatorInstallation installation)
    {
        this.project = project;
        this.files = files;
        this.installation = installation;
    }

    /**
     * @param texture the one of its colors, or {@code null} when it is white
     * @param copies the copy of the picture of a resource
     * @return a copy of the texture that has them, or the same one when there are none
     */
    Link dress(Link texture, MineimatorPictures pictures, Function<String, Link> copies)
    {
        Link material = pictures.material().isEmpty() ? null : copies.apply(pictures.material());
        Link normal = pictures.normal().isEmpty() ? null : copies.apply(pictures.normal());

        if (material == null && normal == null)
        {
            return texture;
        }

        return this.dressed.computeIfAbsent(texture + "\n" + material + "\n" + normal, (key) ->
        {
            try
            {
                return this.create(texture, material, normal, this.isSeus(pictures.material()));
            }
            catch (IOException exception)
            {
                return texture;
            }
        });
    }

    private boolean isSeus(String resource)
    {
        JsonObject data = this.project.resources().get(resource);

        return data != null && (int) MineimatorProjectReader.number(data, "material_format", 2D) == SEUS;
    }

    private Link create(Link texture, Link material, Link normal, boolean seus) throws IOException
    {
        BufferedImage materials = material == null ? null : this.read(material);
        BufferedImage normals = normal == null ? null : this.read(normal);
        BufferedImage colors = texture == null ? null : this.read(texture);

        if (materials == null && normals == null || texture != null && colors == null)
        {
            return texture;
        }

        if (colors == null)
        {
            colors = MineimatorImages.createWhite(materials == null ? normals : materials);
        }

        String path = TEXTURES + this.files.createName(TEXTURES, texture == null ? "white.png" : texture.path.substring(texture.path.lastIndexOf('/') + 1));

        this.write(path + ".png", colors);

        if (materials != null)
        {
            this.write(path + PbrLinks.SPECULAR, seus ? MineimatorImages.toLab(materials) : materials);
        }

        if (normals != null)
        {
            this.write(path + PbrLinks.NORMAL, normals);
        }

        return Link.assets(path + ".png");
    }

    /** The picture that a light projects, where the light places it: the same one when it cannot be read. */
    Link place(Link picture, MineimatorPattern.Baked pattern)
    {
        return this.dressed.computeIfAbsent(picture + "\n" + pattern, (key) ->
        {
            BufferedImage image = this.read(picture);

            if (image == null)
            {
                return picture;
            }

            String path = TEXTURES + this.files.createName(TEXTURES, "pattern") + ".png";

            try
            {
                this.write(path, MineimatorImages.place(image, pattern, PATTERN));

                return Link.assets(path);
            }
            catch (IOException exception)
            {
                return picture;
            }
        });
    }

    /** The first frame of a texture that moves. */
    Link cut(BufferedImage image) throws IOException
    {
        String path = MineimatorAssets.TEXTURES + this.files.createName(MineimatorAssets.TEXTURES, "frame") + ".png";

        this.write(path, image.getSubimage(0, 0, image.getWidth(), image.getWidth()));

        return Link.assets(path);
    }

    private void write(String path, BufferedImage image) throws IOException
    {
        ImageIO.write(image, "png", this.files.create(path).toFile());
    }

    /** A picture the import copied, of this mod or of the game, or {@code null}. */
    BufferedImage read(Link link)
    {
        try
        {
            Path copy = link.source.equals(Link.ASSETS) ? this.files.getCopy(link.path) : null;

            if (copy != null)
            {
                return ImageIO.read(copy.toFile());
            }

            /* Without the files of Mine-imator, the ones of the game that is open */
            if (link.source.equals(GAME) && this.installation != null)
            {
                byte[] bytes = this.installation.read("assets/" + GAME + "/" + link.path);

                return bytes == null ? null : ImageIO.read(new ByteArrayInputStream(bytes));
            }

            if (BBSMod.getProvider() == null)
            {
                return null;
            }

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                return stream == null ? null : ImageIO.read(stream);
            }
        }
        catch (IOException exception)
        {
            return null;
        }
    }
}
