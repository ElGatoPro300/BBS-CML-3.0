package mchorse.bbs_mod.utils.iris;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap;

/**
 * Bridge implemented by {@code RealtimeSettingsMixin} so {@code ShaderPackMixin} can register
 * Iris 1.12 realtime shader options into {@link ShaderCurves}.
 */
public interface RealtimeSettingsBridge
{
    public void bbs$registerCurveVariables();

    public static Object2DoubleMap<String> wrapValues(Object2DoubleMap<String> previous)
    {
        Object2DoubleOpenHashMap<String> wrapped = new CurveValuesMap();

        if (previous != null && !previous.isEmpty())
        {
            wrapped.putAll(previous);
        }

        return wrapped;
    }

    public static final class CurveValuesMap extends Object2DoubleOpenHashMap<String>
    {
        @Override
        public double getDouble(Object key)
        {
            ShaderCurves.ShaderVariable variable = ShaderCurves.getVariable(key);

            if (variable != null && variable.value != null)
            {
                return variable.value;
            }

            return super.getDouble(key);
        }

        @Override
        public double put(String key, double value)
        {
            ShaderCurves.ShaderVariable variable = ShaderCurves.getVariable(key);

            if (variable != null)
            {
                variable.defaultValue = (float) value;
            }

            return super.put(key, value);
        }
    }
}
