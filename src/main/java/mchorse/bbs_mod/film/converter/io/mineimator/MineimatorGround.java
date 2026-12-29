package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorShapes;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.IOException;

/** The ground of a project, when it is not the grass of every new one: here there is a world with its own. */
final class MineimatorGround
{
    private static final String GRASS = "block/grass_block_top";

    private MineimatorGround()
    {}

    /** @return {@code null} when it has none */
    static ModelForm create(JsonObject background, MineimatorAssets assets)
    {
        String name = MineimatorProjectReader.string(background, "ground_name", GRASS);

        if (name.equals(GRASS) || !MineimatorProjectReader.flag(background, "ground_show", true))
        {
            return null;
        }

        Link texture = new Link("minecraft", "textures/" + name.substring(name.indexOf(':') + 1) + ".png");
        BufferedImage image = assets.getMaps().read(texture);

        if (image == null)
        {
            return null;
        }

        try
        {
            ModelForm form = new ModelForm();

            form.model.set(assets.getShape("ground", MineimatorShapes.createGround(MineimatorProjectReader.number(background, "ground_direction", 0D))));
            form.texture.set(image.getHeight() > image.getWidth() ? assets.getMaps().cut(image) : texture);
            form.color.set(Color.rgb(getTint(background, name)));

            return form;
        }
        catch (IOException exception)
        {
            return null;
        }
    }

    /** The textures that the game paints with the color of a biome are gray. */
    private static int getTint(JsonObject background, String name)
    {
        String option = name.contains("water") ? "water_color" : name.endsWith("_leaves") && !name.contains("cherry") && !name.contains("azalea") && !name.contains("pale") ? "foliage_color" : "";
        String fallback = option.equals("water_color") ? "#3F76E4" : option.isEmpty() ? "#FFFFFF" : "#77AB2F";
        String color = option.isEmpty() ? fallback : MineimatorProjectReader.string(background, option, fallback);

        try
        {
            return Integer.parseInt(color.replace("#", ""), 16);
        }
        catch (NumberFormatException exception)
        {
            return 0xFFFFFF;
        }
    }
}
