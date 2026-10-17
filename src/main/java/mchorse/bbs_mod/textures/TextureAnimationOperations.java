package mchorse.bbs_mod.textures;

import java.util.Arrays;

public final class TextureAnimationOperations
{
    private TextureAnimationOperations()
    {}

    public static void enable(TextureProject project, int width, int height)
    {
        if (width < 1 || height < 1 || project.width.get() % width != 0 || project.height.get() % height != 0)
        {
            throw new IllegalArgumentException("Animation frames must tile the texture");
        }

        int count = project.width.get() / width * (project.height.get() / height);
        if (count > 4096)
        {
            throw new IllegalArgumentException("Too many animation frames");
        }
        int[] frames = new int[count];
        int[] times = new int[count];
        Arrays.fill(times, project.frameTime.get());

        for (int i = 0; i < count; i++)
        {
            frames[i] = i;
        }

        project.frameWidth.set(width);
        project.frameHeight.set(height);
        project.frameOrder.set(frames);
        project.frameTimes.set(times);
        project.animated.set(true);
    }

    public static void append(TextureProject project, int sequenceIndex, boolean duplicate)
    {
        int fw = project.frameWidth.get();
        int fh = project.frameHeight.get();
        int columns = project.width.get() / fw;
        int count = columns * (project.height.get() / fh);
        int newHeight = (count + 1) * fh;

        if (project.frameOrder.get().length >= 4096 || newHeight > 16384 || (long) fw * newHeight > 16777216L
            || (long) fw * newHeight * project.layers.getList().size() > 67108864L)
        {
            throw new IllegalArgumentException("Animation exceeds the texture budget");
        }

        int sourceIndex = project.frameOrder.get()[Math.floorMod(sequenceIndex, project.frameOrder.get().length)];

        for (TextureLayer layer : project.layers.getList())
        {
            int[] pixels = new int[fw * newHeight];

            for (int frame = 0; frame < count; frame++)
            {
                PixelRegion region = new PixelRegion(frame % columns * fw, frame / columns * fh, fw, fh);
                int[] image = PixelOperations.crop(layer.pixels.get(), project.width.get(), region);
                System.arraycopy(image, 0, pixels, frame * fw * fh, image.length);

                if (duplicate && frame == sourceIndex)
                {
                    System.arraycopy(image, 0, pixels, count * fw * fh, image.length);
                }
            }

            layer.pixels.set(pixels);
        }

        project.width.set(fw);
        project.height.set(newHeight);
        int[] order = Arrays.copyOf(project.frameOrder.get(), project.frameOrder.get().length + 1);
        int[] times = Arrays.copyOf(project.frameTimes.get(), order.length);
        order[order.length - 1] = count;
        times[times.length - 1] = project.frameTime.get();
        project.frameOrder.set(order);
        project.frameTimes.set(times);
    }

    public static void remove(TextureProject project, int sequenceIndex)
    {
        int[] order = project.frameOrder.get();

        if (order.length <= 1)
        {
            return;
        }

        int index = Math.floorMod(sequenceIndex, order.length);
        int[] frames = new int[order.length - 1];
        int[] times = new int[frames.length];

        for (int i = 0, output = 0; i < order.length; i++)
        {
            if (i != index)
            {
                frames[output] = order[i];
                times[output++] = project.frameTimes.get()[i];
            }
        }

        project.frameOrder.set(frames);
        project.frameTimes.set(times);
    }

    public static void move(TextureProject project, int index, int direction)
    {
        int[] frames = project.frameOrder.get().clone();
        int[] times = project.frameTimes.get().clone();
        int current = Math.floorMod(index, frames.length);
        int next = current + direction;

        if (next >= 0 && next < frames.length)
        {
            int value = frames[current];
            frames[current] = frames[next];
            frames[next] = value;
            value = times[current];
            times[current] = times[next];
            times[next] = value;
            project.frameOrder.set(frames);
            project.frameTimes.set(times);
        }
    }
}
