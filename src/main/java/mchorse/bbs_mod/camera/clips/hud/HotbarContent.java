package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/** Engine-independent HUD properties; items store their serialized data, never engine objects. */
public final class HotbarContent extends HudContent
{
    private final List<HotbarProperty<?>> properties = new ArrayList<>();

    public HotbarContent(String id)
    {
        this(id, KeyframeFactories.STRING);
    }

    public HotbarContent(String id, IKeyframeFactory<String> itemFactory)
    {
        super(id);
        this.number("selected_slot", "items", 0D, 8D, true);
        for (int i = 0; i < 9; i++)
        {
            this.item("slot_" + i, itemFactory);
        }
        this.item("offhand", itemFactory);
        this.toggle("right_offhand", "items", false);
        this.number("health", "health", 20D, 200D, false);
        this.number("max_health", "health", 20D, 200D, false);
        this.number("absorption", "health", 0D, 200D, false);
        this.number("heart_type", "health", 0D, 4D, true);
        this.toggle("hardcore", "health", false);
        this.toggle("regeneration", "health", false);
        this.number("armor", "survival", 0D, 20D, true);
        this.number("hunger", "survival", 20D, 20D, true);
        this.number("saturation", "survival", 5D, 20D, false);
        this.toggle("hunger_effect", "survival", false);
        this.number("air", "survival", 300D, 300D, false);
        this.number("experience", "experience", 0D, 1D, false);
        this.number("level", "experience", 0D, 100000D, true);
        this.number("mount_health", "mount", 0D, 200D, false);
        this.number("mount_max_health", "mount", 20D, 200D, false);
        this.number("horse_jump", "mount", 0D, 1D, false);
        this.number("attack_cooldown", "mount", 1D, 1D, false);
        for (String component : List.of("hotbar", "health", "armor", "hunger", "air", "experience"))
        {
            this.toggle("show_" + component, "visibility", true);
        }
        this.toggle("show_mount_health", "visibility", false);
        this.toggle("show_horse_jump", "visibility", false);
        this.toggle("show_attack_cooldown", "visibility", false);
    }

    public List<HotbarProperty<?>> properties()
    {
        return List.copyOf(this.properties);
    }

    private void number(String id, String category, double initial, double maximum, boolean integer)
    {
        this.register(new HotbarProperty<>(id, category, new ValueDouble("value", initial, 0D, maximum), KeyframeFactories.DOUBLE, maximum, integer));
    }

    private void toggle(String id, String category, boolean initial)
    {
        this.register(new HotbarProperty<>(id, category, new ValueBoolean("value", initial), KeyframeFactories.BOOLEAN, 1D, false));
    }

    private void item(String id, IKeyframeFactory<String> factory)
    {
        this.register(new HotbarProperty<>(id, "items", new ValueString("value", ""), factory, 0D, false));
    }

    private void register(HotbarProperty<?> property)
    {
        this.properties.add(property);
        this.add(property);
    }

    public MapType sample(float tick, boolean animated, MapType source)
    {
        return this.sample(tick, animated, source, null, null);
    }

    public MapType sample(
        float tick,
        boolean animated,
        MapType source,
        Clip clip,
        ClipContext<?, ?> context
    )
    {
        MapType result = new MapType();
        for (HotbarProperty<?> property : this.properties)
        {
            Object value = property.sample(tick, animated, clip, context);
            boolean override = animated && !property.track.isEmpty();
            if (source != null && source.has(property.getId()) && !property.category.equals("visibility") && !override)
            {
                result.put(property.getId(), source.get(property.getId()).copy());
            }
            else if (value instanceof Number number)
            {
                double resolved = Math.max(0D, Math.min(property.maximum, number.doubleValue()));
                result.putDouble(property.getId(), property.integer ? Math.floor(resolved) : resolved);
            }
            else if (value instanceof Boolean flag)
            {
                result.putBool(property.getId(), flag);
            }
            else
            {
                result.putString(property.getId(), (String) value);
            }
        }
        return result;
    }
}
