package mchorse.bbs_mod.text.style;

import java.util.Arrays;

/** The coverage of a letter, 0 to 1 for each pixel, and what makes the shape of its strokes and shadows out of it. */
public final class GlyphMask
{
    private static final float FAR = 1.0E12F;

    public final int width;
    public final int height;
    public final float[] values;

    public GlyphMask(int width, int height, float[] values)
    {
        this.width = width;
        this.height = height;
        this.values = values;
    }

    /** The same picture with another amount of pixels and an empty border around it. Each pixel is the average of what it covers. */
    public GlyphMask resize(float scale, int border)
    {
        int w = Math.max(1, (int) Math.ceil(this.width * scale - 1.0E-3F));
        int h = Math.max(1, (int) Math.ceil(this.height * scale - 1.0E-3F));
        GlyphMask out = new GlyphMask(w + border * 2, h + border * 2, new float[(w + border * 2) * (h + border * 2)]);

        for (int y = 0; y < h; y++)
        {
            for (int x = 0; x < w; x++)
            {
                out.values[(y + border) * out.width + x + border] = this.average(x / scale, y / scale, (x + 1) / scale, (y + 1) / scale);
            }
        }

        return out;
    }

    private float average(float x1, float y1, float x2, float y2)
    {
        float sum = 0F;

        for (int y = (int) y1; y < Math.min(this.height, Math.ceil(y2)); y++)
        {
            float tall = Math.min(y + 1, y2) - Math.max(y, y1);

            for (int x = (int) x1; x < Math.min(this.width, Math.ceil(x2)); x++)
            {
                sum += this.values[y * this.width + x] * tall * (Math.min(x + 1, x2) - Math.max(x, x1));
            }
        }

        return Math.min(1F, Math.max(0F, sum / ((x2 - x1) * (y2 - y1))));
    }

    /** Everything that is up to this many pixels away from the letter, with round corners. */
    public GlyphMask grow(float radius)
    {
        if (radius <= 0F)
        {
            return this;
        }

        float[] squared = new float[this.values.length];

        for (int i = 0; i < squared.length; i++)
        {
            squared[i] = this.values[i] >= 0.5F ? 0F : FAR;
        }

        float[] line = new float[Math.max(this.width, this.height)];
        Envelope envelope = new Envelope(line.length);

        for (int x = 0; x < this.width; x++)
        {
            for (int y = 0; y < this.height; y++)
            {
                line[y] = squared[y * this.width + x];
            }

            envelope.transform(line, this.height);

            for (int y = 0; y < this.height; y++)
            {
                squared[y * this.width + x] = envelope.out[y];
            }
        }

        float[] out = new float[this.values.length];

        for (int y = 0; y < this.height; y++)
        {
            System.arraycopy(squared, y * this.width, line, 0, this.width);
            envelope.transform(line, this.width);

            for (int x = 0; x < this.width; x++)
            {
                int i = y * this.width + x;

                out[i] = Math.max(this.values[i], Math.max(0F, Math.min(1F, radius + 0.5F - (float) Math.sqrt(envelope.out[x]))));
            }
        }

        return new GlyphMask(this.width, this.height, out);
    }

    /** Spreads the edges over this many pixels to each side. */
    public GlyphMask blur(float radius)
    {
        if (radius <= 0F)
        {
            return this;
        }

        /* Three boxes in a row are close to a bell */
        float box = radius / 3F;
        float[] from = this.values.clone();
        float[] to = new float[from.length];

        for (int i = 0; i < 3; i++)
        {
            for (int y = 0; y < this.height; y++)
            {
                box(from, to, y * this.width, 1, this.width, box);
            }

            for (int x = 0; x < this.width; x++)
            {
                box(to, from, x, this.width, this.height, box);
            }
        }

        return new GlyphMask(this.width, this.height, from);
    }

    private static void box(float[] from, float[] to, int start, int step, int count, float radius)
    {
        int whole = (int) radius;
        float part = radius - whole;
        float total = 0F;

        for (int i = 0; i < Math.min(count, whole + 1); i++)
        {
            total += from[start + i * step];
        }

        for (int i = 0; i < count; i++)
        {
            float sides = at(from, start, step, count, i - whole - 1) + at(from, start, step, count, i + whole + 1);

            to[start + i * step] = (total + sides * part) / (radius * 2F + 1F);
            total += at(from, start, step, count, i + whole + 1) - at(from, start, step, count, i - whole);
        }
    }

    private static float at(float[] values, int start, int step, int count, int i)
    {
        return i < 0 || i >= count ? 0F : values[start + i * step];
    }

    /** The squared distance to the closest filled pixel along a line (Felzenszwalb and Huttenlocher). */
    private static final class Envelope
    {
        private final int[] places;
        private final float[] limits;
        private final float[] out;

        private Envelope(int size)
        {
            this.places = new int[size];
            this.limits = new float[size + 1];
            this.out = new float[size];
        }

        private void transform(float[] line, int count)
        {
            int k = -1;

            for (int q = 0; q < count; q++)
            {
                if (line[q] >= FAR)
                {
                    continue;
                }

                float limit = -FAR;

                while (k >= 0)
                {
                    int p = this.places[k];

                    limit = ((line[q] + (float) q * q) - (line[p] + (float) p * p)) / (2F * (q - p));

                    if (limit > this.limits[k])
                    {
                        break;
                    }

                    k -= 1;
                    limit = -FAR;
                }

                k += 1;
                this.places[k] = q;
                this.limits[k] = limit;
                this.limits[k + 1] = FAR;
            }

            if (k < 0)
            {
                Arrays.fill(this.out, 0, count, FAR);

                return;
            }

            int at = 0;

            for (int q = 0; q < count; q++)
            {
                while (at < k && this.limits[at + 1] < q)
                {
                    at += 1;
                }

                float away = q - this.places[at];

                this.out[q] = away * away + line[this.places[at]];
            }
        }
    }
}
