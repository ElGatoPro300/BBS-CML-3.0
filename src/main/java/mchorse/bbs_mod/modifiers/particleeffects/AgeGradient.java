package mchorse.bbs_mod.modifiers.particleeffects;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The colour a particle has by the part of its life it has lived, from 0 at its birth to 1 at its end: a few colours at positions, blended
 * between. It multiplies the colour the game gave the particle, so white leaves it as it is. Stored as text ({@code position:AARRGGBB}
 * pairs with a semicolon between them), not animatable. Pure Java.
 */
public final class AgeGradient
{
    public static final int MIN_STOPS = 2;
    public static final int MAX_STOPS = 8;
    /** White that fades out: what a particle with a gradient on does until the author changes it. */
    public static final String DEFAULT = "0:FFFFFFFF;1:00FFFFFF";

    /** @param argb the colour of the stop, with its opacity in the high byte */
    public record Stop(float position, int argb)
    {}

    private final List<Stop> stops;

    private AgeGradient(List<Stop> stops)
    {
        this.stops = stops;
    }

    /** The gradient of a text; the default when it does not give two stops or more. Stops past the maximum are left out. */
    public static AgeGradient parse(String text)
    {
        List<Stop> stops = parseStops(text);

        return new AgeGradient(stops.size() < MIN_STOPS ? parseStops(DEFAULT) : stops);
    }

    /** The stops of a text, as they are written, in that order. */
    public static List<Stop> parseStops(String text)
    {
        List<Stop> stops = new ArrayList<>();

        for (String part : text == null ? new String[0] : text.split(";"))
        {
            String[] pair = part.trim().split(":");

            if (pair.length != 2 || stops.size() >= MAX_STOPS)
            {
                continue;
            }

            try
            {
                stops.add(new Stop(Math.max(0F, Math.min(1F, Float.parseFloat(pair[0]))), (int) Long.parseLong(pair[1], 16)));
            }
            catch (NumberFormatException exception)
            {
                /* A stop that does not read is left out */
            }
        }

        return stops;
    }

    public static String format(List<Stop> stops)
    {
        StringBuilder text = new StringBuilder();

        for (Stop stop : stops)
        {
            text.append(text.length() == 0 ? "" : ";").append(stop.position()).append(':').append(String.format("%08X", stop.argb()));
        }

        return text.toString();
    }

    /**
     * The colour at a part of the life, as four numbers from 0 to 1 (red, green, blue, opacity).
     *
     * @param life the part of the life lived, clamped to 0 to 1
     * @param out  where the four numbers go
     */
    public void colorAt(float life, float[] out)
    {
        List<Stop> order = new ArrayList<>(this.stops);

        order.sort(Comparator.comparingDouble(Stop::position));

        float at = Math.max(0F, Math.min(1F, life));
        Stop first = order.get(0);
        Stop last = order.get(order.size() - 1);

        if (at <= first.position())
        {
            unpack(first.argb(), out);

            return;
        }

        for (int i = 1; i < order.size(); i++)
        {
            Stop previous = order.get(i - 1);
            Stop next = order.get(i);

            if (at <= next.position())
            {
                float span = next.position() - previous.position();
                float mix = span <= 0F ? 1F : (at - previous.position()) / span;
                float[] from = new float[4];
                float[] to = new float[4];

                unpack(previous.argb(), from);
                unpack(next.argb(), to);

                for (int channel = 0; channel < 4; channel++)
                {
                    out[channel] = from[channel] + (to[channel] - from[channel]) * mix;
                }

                return;
            }
        }

        unpack(last.argb(), out);
    }

    private static void unpack(int argb, float[] out)
    {
        out[0] = (argb >> 16 & 255) / 255F;
        out[1] = (argb >> 8 & 255) / 255F;
        out[2] = (argb & 255) / 255F;
        out[3] = (argb >>> 24) / 255F;
    }
}
