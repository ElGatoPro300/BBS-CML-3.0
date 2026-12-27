package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The numbers of an effect of CML 2 as the published variables of a Variables modifier, which the formulas read. An effect stays
 * editable that way: its numbers have their fields and their tracks instead of being written inside of the formulas.
 */
public final class Cml2Variables
{
    private final MapType modifier;

    public Cml2Variables(String place, String name, FsModifiers modifiers)
    {
        this.modifier = modifiers.get(place, "variables", name);
        this.modifier.putString("name", name);
    }

    /** How the formulas read a variable. */
    public static String read(String name)
    {
        return "var." + name;
    }

    /** The modifier that adds a formula to some components of the transform of the form. */
    public static MapType math(String place, String name, String component, FsModifiers modifiers)
    {
        MapType math = modifiers.get(place, "math", name);
        MapType components = new MapType();
        ListType selected = new ListType();

        for (String axis : List.of("_x", "_y", "_z"))
        {
            selected.addString(component + axis);
        }

        components.put("selected", selected);
        math.put("components", components);

        return math;
    }

    public void set(String name, float value)
    {
        this.declare(name).putFloat("value", value);
    }

    public void key(MapType keyed, String name, MapType channel, ToDoubleFunction<MapType> value, MigrationContext context)
    {
        String uid = this.declare(name).getString("uid");
        String path = ModifierKeyframePaths.variablePath(this.modifier.getString("instance_id"), uid);

        FsModifiers.key(keyed, path, channel, (data) -> new FloatType((float) value.applyAsDouble(data instanceof MapType map ? map : new MapType())), context);
    }

    /** Makes a rule write a parameter of every copy of a generator. */
    public void rule(MapType generator, String parameter, String expression)
    {
        ListType rules = this.modifier.getList("rules");
        MapType rule = new MapType();

        rule.putString("rule_id", this.modifier.getString("instance_id") + "_" + parameter);
        rule.putString("mode", "expression");
        rule.putString("target_modifier", generator.getString("instance_id"));
        rule.putString("target_param", parameter);
        rule.putString("op", "set");
        rule.putString("condition", "1");
        rule.putString("expression", expression);

        for (BaseType data : rules)
        {
            if (data instanceof MapType map && map.getString("target_param").equals(parameter))
            {
                return;
            }
        }

        rules.add(rule);
        this.modifier.put("rules", rules);
    }

    private MapType declare(String name)
    {
        ListType variables = this.modifier.getList("variables");

        for (BaseType data : variables)
        {
            if (data instanceof MapType map && map.getString("name").equals(name))
            {
                return map;
            }
        }

        MapType variable = new MapType();

        variable.putString("uid", name);
        variable.putString("name", name);
        variable.putString("type", "float");
        variable.putBool("published", true);
        variables.add(variable);
        this.modifier.put("variables", variables);

        return variable;
    }
}
