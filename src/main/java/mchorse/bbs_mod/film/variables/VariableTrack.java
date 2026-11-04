package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Random;

/**
 * One float track of the variables timeline: the stable name formulas read it by
 * ({@code bbs.local.<name>} or {@code bbs.global.<name>}, depending on the store that
 * owns it), an optional display label, the colour of the track and its keyframes.
 * The float type of the timeline is kept in a double channel, as the curves of
 * the Curve clip. Zero-UI.
 */
public class VariableTrack extends ValueGroup
{
    public static final int DEFAULT_COLOR = 0x7CCAC7;

    private static final String KEYFRAMES = "keyframes";

    public final ValueString name = new ValueString("name", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueInt color = new ValueInt("color", DEFAULT_COLOR).color();
    public final KeyframeChannel<Double> keyframes = new KeyframeChannel<>(KEYFRAMES, KeyframeFactories.DOUBLE);

    /**
     * A random RGB colour for a new track: any hue, saturated and bright enough
     * to read on the dark timeline.
     */
    public static int randomColor(Random random)
    {
        float hue = random.nextFloat();
        float saturation = 0.5F + random.nextFloat() * 0.25F;
        float value = 0.85F + random.nextFloat() * 0.1F;

        return Colors.HSVtoRGB(hue, saturation, value).getRGBColor() & Colors.RGB;
    }

    private static boolean isFloatChannel(BaseType channel)
    {
        return channel.isMap() && KeyframeFactories.FACTORIES.get(channel.asMap().getString("type")) == KeyframeFactories.DOUBLE;
    }

    public VariableTrack(String id)
    {
        super(id);

        this.add(this.name);
        this.add(this.label);
        this.add(this.color);
        this.add(this.keyframes);
    }

    public String getName()
    {
        return this.name.get();
    }

    /** The label when it has one, otherwise the name. */
    public String getDisplayLabel()
    {
        String label = this.label.get().trim();

        return label.isEmpty() ? this.getName() : label;
    }

    @Override
    public void fromData(BaseType data)
    {
        /* Only float tracks exist: keys of another (or an unknown) value type are not read */
        if (data.isMap() && data.asMap().has(KEYFRAMES) && !isFloatChannel(data.asMap().get(KEYFRAMES)))
        {
            MapType map = (MapType) data.asMap().copy();

            map.remove(KEYFRAMES);
            this.keyframes.removeAll(false);

            data = map;
        }

        super.fromData(data);
    }
}
