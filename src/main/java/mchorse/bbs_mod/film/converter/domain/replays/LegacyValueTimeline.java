package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Read-only sampling for legacy compound tracks; every sample owns its interpolation context. */
public final class LegacyValueTimeline
{
    private final List<MapType> keys = new ArrayList<>();
    private final boolean color;

    public LegacyValueTimeline(BaseType data)
    {
        this(data, data instanceof MapType map ? map.getString("type") : "");
    }

    public LegacyValueTimeline(BaseType data, String field)
    {
        MapType channel = KeyframeChannelMigrator.channel(data, "", 1D);
        this.color = field.equals("paint_color") || field.equals("glowing_color")
            || data instanceof MapType map && map.getString("type").equals("color");
        for (BaseType key : channel.getList("keyframes"))
        {
            MapType copy = key.asMap().copy().asMap();
            if ((field.equals("paint") || field.equals("glow")) && copy.get("value") instanceof MapType value)
            {
                for (String rgb : List.of("r", "g", "b")) if (!value.has(rgb)) value.putDouble(rgb, 1D);
                if (!value.has("intensity")) value.putDouble("intensity", 0D);
                if (!value.has("sync")) value.putBool("sync", false);
                if (field.equals("glow") && !value.has("paintOnly")) value.putBool("paintOnly", false);
                MapType transform = value.getMap("transform");
                for (String axis : List.of("X", "Y", "Z"))
                {
                    if (!transform.has("scale" + axis)) transform.putDouble("scale" + axis, 1D);
                    for (String prefix : List.of("offset", "rotate", "pivot"))
                    {
                        if (!transform.has(prefix + axis)) transform.putDouble(prefix + axis, 0D);
                    }
                }
                if (!transform.has("shape")) transform.putString("shape", "BOX");
                value.put("transform", transform);
            }
            this.keys.add(copy);
        }
        this.keys.sort(Comparator.comparingDouble(key -> key.getDouble("tick")));
    }

    public List<MapType> keys()
    {
        return List.copyOf(this.keys);
    }

    public BaseType sample(double tick, BaseType fallback)
    {
        if (this.keys.isEmpty()) return fallback == null ? new MapType() : fallback.copy();
        int index = 0;
        while (index + 1 < this.keys.size() && this.keys.get(index + 1).getDouble("tick") <= tick) index++;
        MapType a = this.keys.get(index);
        if (tick <= this.keys.getFirst().getDouble("tick")) return this.keys.getFirst().get("value").copy();
        if (index + 1 == this.keys.size()) return a.get("value").copy();
        MapType b = this.keys.get(index + 1);
        MapType pre = this.keys.get(Math.max(0, index - 1));
        MapType post = this.keys.get(Math.min(this.keys.size() - 1, index + 2));
        double duration = a.getDouble("duration", 0D);
        if (duration <= 0D) duration = b.getDouble("tick") - a.getDouble("tick");
        double x = Math.max(0D, Math.min(1D, (tick - a.getDouble("tick")) / duration));
        IInterp interpolation = Interpolations.MAP.getOrDefault(InterpolationMigration.id(a.get("interp")), Interpolations.LINEAR);
        ListType args = InterpolationMigration.arguments(a.get("interp"));
        if (this.color) return this.color(pre.get("value"), a.get("value"), b.get("value"), post.get("value"), interpolation, x, args);
        return this.mix(pre.get("value"), a.get("value"), b.get("value"), post.get("value"), interpolation, x, args);
    }

    private BaseType mix(BaseType pre, BaseType a, BaseType b, BaseType post, IInterp interpolation, double x, ListType args)
    {
        if (a != null && b != null && a.isNumeric() && b.isNumeric())
        {
            InterpContext context = new InterpContext().set(this.number(pre, a), this.number(a, a), this.number(b, b), this.number(post, b), x);
            context.extra(this.arg(args, 0), this.arg(args, 1), this.arg(args, 2), this.arg(args, 3));
            if (interpolation == Interpolations.NURBS)
            {
                context.weights(this.weight(args, 2), this.weight(args, 0), this.weight(args, 1), this.weight(args, 3));
            }
            return new DoubleType(interpolation.interpolate(context));
        }
        if (a instanceof MapType am && b instanceof MapType bm)
        {
            MapType result = new MapType();
            Set<String> fields = new HashSet<>(am.keys());
            fields.addAll(bm.keys());
            MapType pm = pre instanceof MapType map ? map : am;
            MapType qm = post instanceof MapType map ? map : bm;
            for (String field : fields)
            {
                if (field.equals("sync") || field.equals("paintOnly"))
                {
                    BaseType selected = x >= 0.5D ? bm.get(field) : am.get(field);
                    if (selected != null) result.put(field, selected.copy());
                }
                else result.put(field, this.mix(pm.get(field), am.get(field), bm.get(field), qm.get(field), interpolation, x, args));
            }
            return result;
        }
        BaseType selected = x >= 0.5D ? b : a;
        if (selected == null) selected = a == null ? b : a;
        return selected == null ? new MapType() : selected.copy();
    }

    private BaseType color(BaseType pre, BaseType a, BaseType b, BaseType post, IInterp interpolation, double x, ListType args)
    {
        MapType result = this.mix(this.unpack(pre), this.unpack(a), this.unpack(b), this.unpack(post), interpolation, x, args).asMap();
        int packed = 0;
        for (int i = 0; i < 4; i++)
        {
            double value = result.getDouble("c" + i);
            packed |= ((int) Math.round(Math.max(0D, Math.min(255D, value)))) << (i * 8);
            result.remove("c" + i);
        }
        result.put("color", new IntType(packed));
        return result;
    }

    private MapType unpack(BaseType value)
    {
        MapType result = value instanceof MapType map ? map.copy().asMap() : new MapType();
        int color = value != null && value.isNumeric() ? value.asNumeric().intValue() : result.getInt("color", 0xFFFFFFFF);
        for (int i = 0; i < 4; i++) result.putInt("c" + i, (color >>> (i * 8)) & 255);
        result.remove("color");
        return result;
    }

    private double number(BaseType value, BaseType fallback)
    {
        return value != null && value.isNumeric() ? value.asNumeric().doubleValue() : fallback.asNumeric().doubleValue();
    }

    private double arg(ListType args, int index)
    {
        return index < args.size() ? args.getDouble(index) : 0D;
    }

    private double weight(ListType args, int index)
    {
        double value = this.arg(args, index);
        return value > 0D ? value : 1D;
    }
}
