package mchorse.bbs_mod.models.scene;

import java.util.Arrays;

/** Native interpolation of scene tracks; quaternion tracks never pass through Euler angles. */
public final class SceneAnimation
{
    private SceneAnimation()
    {}

    public static void sample(ModelScene.Track track, float time, float[] output)
    {
        float[] times = track.times();
        int size = track.components();
        boolean cubic = track.interpolation().equals("CUBICSPLINE");
        int stride = size * (cubic ? 3 : 1);
        int found = Arrays.binarySearch(times, time);
        int a = found >= 0 ? found : Math.max(0, -found - 2);
        int b = Math.min(a + 1, times.length - 1);
        float duration = times[b] - times[a];
        float factor = duration <= 0F ? 0F : Math.max(0F, Math.min(1F, (time - times[a]) / duration));
        float[] values = track.values();
        int first = a * stride + (cubic ? size : 0);
        int second = b * stride + (cubic ? size : 0);

        if (track.path().equals("rotation") && !cubic && !track.interpolation().equals("STEP"))
        {
            float dot = 0F;
            for (int component = 0; component < 4; component++) dot += values[first + component] * values[second + component];
            float absoluteDot = Math.abs(dot);
            float from = 1F - factor;
            float to = factor;

            if (absoluteDot < 0.9995F)
            {
                double angle = Math.acos(Math.max(-1D, Math.min(1D, absoluteDot)));
                double sine = Math.sin(angle);
                from = (float) (Math.sin((1F - factor) * angle) / sine);
                to = (float) (Math.sin(factor * angle) / sine);
            }

            if (dot < 0F) to = -to;
            float length = 0F;
            for (int component = 0; component < 4; component++)
            {
                output[component] = values[first + component] * from + values[second + component] * to;
                length += output[component] * output[component];
            }
            length = (float) Math.sqrt(length);
            for (int component = 0; component < 4; component++) output[component] /= length;

            return;
        }

        for (int component = 0; component < size; component++)
        {
            float from = values[first + component];
            float to = values[second + component];

            if (track.interpolation().equals("STEP"))
            {
                output[component] = from;
            }
            else if (cubic)
            {
                float t2 = factor * factor;
                float t3 = t2 * factor;
                output[component] = (2F * t3 - 3F * t2 + 1F) * from
                    + (t3 - 2F * t2 + factor) * duration * values[first + size + component]
                    + (-2F * t3 + 3F * t2) * to
                    + (t3 - t2) * duration * values[second - size + component];
            }
            else
            {
                output[component] = from + (to - from) * factor;
            }
        }

        if (track.path().equals("rotation"))
        {
            float length = (float) Math.sqrt(output[0] * output[0] + output[1] * output[1] + output[2] * output[2] + output[3] * output[3]);

            for (int component = 0; component < 4; component++)
            {
                output[component] /= length;
            }
        }
    }
}
