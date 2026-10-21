package mchorse.bbs_mod.models.mineimator;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.util.function.Function;

/** A shape's inherited image and UV dimensions are independent of the root material. */
record MineimatorTexture(String name, int width, int height, BufferedImage image)
{
    static MineimatorTexture resolve(JsonObject object, MineimatorTexture inherited, Function<String, BufferedImage> images)
    {
        String name = object.has("texture") ? object.get("texture").getAsString().replace('\\', '/') : inherited.name();
        BufferedImage image = name.equals(inherited.name()) ? inherited.image() : images.apply(name);
        JsonArray size = MineimatorValues.array(object, "texture_size");
        boolean changed = !name.equals(inherited.name());
        int width = size.size() >= 2 ? size.get(0).getAsInt() : changed && image != null ? image.getWidth() : inherited.width();
        int height = size.size() >= 2 ? size.get(1).getAsInt() : changed && image != null ? image.getHeight() : inherited.height();
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid Mine-imator texture dimensions");

        return new MineimatorTexture(name, width, height, image);
    }
}
