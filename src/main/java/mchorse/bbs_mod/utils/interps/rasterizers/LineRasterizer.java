package mchorse.bbs_mod.utils.interps.rasterizers;

import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Vector2d;
import org.joml.Vector2i;

import java.util.function.BiConsumer;

public class LineRasterizer extends BaseRasterizer
{
    public Vector2d start;
    public Vector2d end;

    /** Inclusive integer sampling for painting, including a stationary single-pixel stroke. */
    public static void rasterize(int x1, int y1, int x2, int y2, boolean includeStart, BiConsumer<Integer, Integer> consumer)
    {
        LineRasterizer line = new LineRasterizer(new Vector2d(x1, y1), new Vector2d(x2, y2));
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));

        for (int i = includeStart ? 0 : 1; i <= steps; i++)
        {
            Vector2i point = line.calculate(steps == 0 ? 0F : i / (float) steps);
            consumer.accept(point.x, point.y);
        }
    }

    public LineRasterizer(Vector2d start, Vector2d end)
    {
        this.start = start;
        this.end = end;
    }

    @Override
    protected Vector2i calculate(float i)
    {
        double x = Lerps.lerp(this.start.x, this.end.x, i);
        double y = Lerps.lerp(this.start.y, this.end.y, i);

        return new Vector2i((int) Math.round(x), (int) Math.round(y));
    }
}
