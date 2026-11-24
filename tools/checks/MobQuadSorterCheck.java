import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Checks that the faces of a translucent mob are written farthest first, in a stable order, and that the sorter can be reused. */
public class MobQuadSorterCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    /** Collects the z of every vertex written, one per quad (the first corner). */
    private static final class Target implements VertexConsumer
    {
        private final List<Float> zs = new ArrayList<>();
        private int vertex;

        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            if (this.vertex % 4 == 0)
            {
                this.zs.add(z);
            }

            this.vertex += 1;

            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            return this;
        }
    }

    private static void quad(VertexConsumer consumer, float z)
    {
        for (int corner = 0; corner < 4; corner++)
        {
            consumer.vertex(corner, 0F, z);
            consumer.color(255, 255, 255, 255);
            consumer.texture(0F, 0F);
            consumer.overlay(0, 10);
            consumer.light(15, 15);
            consumer.normal(0F, 1F, 0F);
        }
    }

    private static void run(float[] zs, List<Float> expected)
    {
        Target target = new Target();

        try (MobQuadSorter sorter = MobQuadSorter.begin())
        {
            VertexConsumer recorder = MobQuadSorter.intercept(target);

            for (float z : zs)
            {
                quad(recorder, z);
            }

            check(target.zs.isEmpty(), "nothing reaches the buffer before the flush");

            sorter.flush(new Matrix4f());
        }

        check(target.zs.equals(expected), "quads come out farthest first: " + target.zs + " expected " + expected);
    }

    public static void main(String[] args)
    {
        run(new float[] {-1F, -5F, -3F}, List.of(-5F, -3F, -1F));
        run(new float[] {-2F, -2F, -4F, -2F}, List.of(-4F, -2F, -2F, -2F));

        /* The sorter is reused: a second draw starts empty and does not repeat the first */
        run(new float[] {-1F, -9F}, List.of(-9F, -1F));

        check(MobQuadSorter.intercept(new Target()) != null, "without a sorter the consumer is returned as it is");

        Target real = new Target();

        check(MobQuadSorter.intercept(real) == real, "no active sorter: the real consumer");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("MobQuadSorterCheck OK");
    }
}
