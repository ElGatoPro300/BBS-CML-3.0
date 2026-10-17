package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.Arrays;

/** Editable document data, independent of widgets, native memory and GPU objects. */
public final class TextureProject extends ValueGroup
{
    public final ValueInt width = new ValueInt("width", 1, 1, 4096);
    public final ValueInt height = new ValueInt("height", 1, 1, 16384);
    public final ValueInt active = new ValueInt("active", 0, 0, 127);
    public final ValueInt frameWidth = new ValueInt("frame_width", 1, 1, 4096);
    public final ValueInt frameHeight = new ValueInt("frame_height", 1, 1, 4096);
    public final ValueInt frameTime = new ValueInt("frame_time", 2, 1, 1200);
    public final ValueBoolean animated = new ValueBoolean("animated", false);
    public final ValueString pngHash = new ValueString("png_hash", "");
    public final ValuePixels frameOrder = new ValuePixels("frame_order");
    public final ValuePixels frameTimes = new ValuePixels("frame_times");
    public final ValueList<TextureLayer> layers = new ValueList<>("layers")
    {
        @Override
        protected TextureLayer create(String id)
        {
            return new TextureLayer(id);
        }
    };

    public TextureProject()
    {
        super("texture_project");
        this.add(this.width);
        this.add(this.height);
        this.add(this.active);
        this.add(this.layers);
        this.add(this.animated);
        this.add(this.pngHash);
        this.add(this.frameWidth);
        this.add(this.frameHeight);
        this.add(this.frameTime);
        this.add(this.frameOrder);
        this.add(this.frameTimes);
    }

    public TextureLayer layer()
    {
        return this.layers.getList().get(Math.min(this.active.get(), this.layers.getList().size() - 1));
    }

    public void initialize(int width, int height, int[] pixels, String name)
    {
        if (width < 1 || height < 1 || width > 4096 || height > 16384 || (long) width * height > 16777216L)
        {
            throw new IllegalArgumentException("Texture exceeds the pixel budget");
        }
        this.width.set(width);
        this.height.set(height);
        this.frameWidth.set(Math.min(width, height));
        this.frameHeight.set(Math.min(width, height));
        this.layers.getAllTyped().clear();
        this.addLayer(name, pixels);
    }

    public void addLayer(String name, int[] pixels)
    {
        if (this.layers.getList().size() >= 128 || pixels.length != this.width.get() * this.height.get()
            || (long) pixels.length * (this.layers.getList().size() + 1) > 67108864L)
        {
            throw new IllegalArgumentException("Invalid texture layer");
        }

        TextureLayer layer = new TextureLayer(String.valueOf(this.layers.getList().size()));
        layer.name.set(name);
        layer.pixels.set(pixels);
        this.layers.add(layer);
        this.active.set(this.layers.getList().size() - 1);
    }

    public int composite(int index)
    {
        int result = 0;

        for (TextureLayer layer : this.layers.getList())
        {
            if (!layer.visible.get())
            {
                continue;
            }

            int color = layer.pixels.get()[index];
            int mode = layer.blend.get();

            if (mode > 0)
            {
                int mixed = color & 0xff000000;

                for (int shift = 0; shift <= 16; shift += 8)
                {
                    int a = (color >>> shift) & 255;
                    int b = (result >>> shift) & 255;
                    mixed |= (mode == 1 ? a * b / 255 : 255 - (255 - a) * (255 - b) / 255) << shift;
                }

                color = (result >>> 24) == 0 ? color : mixed;
            }

            result = PixelOperations.blend(result, color, layer.opacity.get(), false, false);
        }

        return result;
    }

    public int[] flatten()
    {
        int[] pixels = new int[this.width.get() * this.height.get()];

        for (int i = 0; i < pixels.length; i++)
        {
            pixels[i] = this.composite(i);
        }

        return pixels;
    }

    public void resize(int width, int height, boolean scale, int anchorX, int anchorY)
    {
        if (width < 1 || height < 1 || width > 4096 || height > 16384 || (long) width * height > 16777216L
            || (long) width * height * this.layers.getList().size() > 67108864L)
        {
            throw new IllegalArgumentException("Texture exceeds the pixel budget");
        }

        for (TextureLayer layer : this.layers.getList())
        {
            layer.pixels.set(PixelOperations.resize(layer.pixels.get(), this.width.get(), this.height.get(), width, height, scale, anchorX, anchorY));
        }

        this.width.set(width);
        this.height.set(height);
    }

    public boolean valid()
    {
        int count = this.width.get() * this.height.get();

        if (count < 1 || count > 16777216 || this.layers.getList().isEmpty() || this.layers.getList().size() > 128
            || (long) count * this.layers.getList().size() > 67108864L
            || this.layers.getList().stream().anyMatch((layer) -> layer.pixels.get().length != count))
        {
            return false;
        }
        if (!this.animated.get())
        {
            return true;
        }
        int columns = this.width.get() / this.frameWidth.get();
        int rows = this.height.get() / this.frameHeight.get();
        return columns > 0 && rows > 0 && this.width.get() % this.frameWidth.get() == 0
            && this.height.get() % this.frameHeight.get() == 0 && this.frameOrder.get().length > 0
            && this.frameOrder.get().length <= 4096 && this.frameOrder.get().length == this.frameTimes.get().length
            && Arrays.stream(this.frameOrder.get()).allMatch((index) -> index >= 0 && index < columns * rows)
            && Arrays.stream(this.frameTimes.get()).allMatch((time) -> time >= 1 && time <= 1200);
    }
}
