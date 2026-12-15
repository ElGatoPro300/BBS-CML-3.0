package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoAnimationsConfig;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;

public class ActionsConfig implements IMapSerializable
{

    public Map<String, ActionConfig> actions = new HashMap<>();
    /** The procedural motions of the bones, stored next to the actions under a key of their own. */
    public GeckoAnimationsConfig geckoAnimations = new GeckoAnimationsConfig();

    public static void removeDefaultActions(Map<String, ActionConfig> map)
    {
        Iterator<Map.Entry<String, ActionConfig>> it = map.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<String, ActionConfig> entry = it.next();
            String key = entry.getKey();
            ActionConfig config = entry.getValue();

            if (config.isDefault(key))
            {
                it.remove();
            }
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof ActionsConfig)
        {
            ActionsConfig config = (ActionsConfig) obj;

            return this.actions.equals(config.actions) && Objects.equals(this.geckoAnimations, config.geckoAnimations);
        }

        return false;
    }

    public void copy(ActionsConfig config)
    {
        this.actions.clear();
        this.geckoAnimations.copy(config.geckoAnimations);

        for (Map.Entry<String, ActionConfig> entry : config.actions.entrySet())
        {
            this.actions.put(entry.getKey(), entry.getValue().copy());
        }
    }

    /** Model defaults with explicit per-form overrides, including disabled slots. */
    public static ActionsConfig resolve(ActionsConfig defaults, ActionsConfig overrides)
    {
        ActionsConfig result = new ActionsConfig();
        result.copy(defaults);

        if (overrides.geckoAnimations.enabled)
        {
            result.geckoAnimations.copy(overrides.geckoAnimations);
        }

        for (Map.Entry<String, ActionConfig> entry : overrides.actions.entrySet())
        {
            result.actions.put(entry.getKey(), entry.getValue().copy());
        }
        return result;
    }

    public ActionConfig getConfig(String key)
    {
        ActionConfig output = this.actions.get(key);

        return output == null ? new ActionConfig(key) : output;
    }

    @Override
    public void toData(MapType data)
    {
        if (!this.geckoAnimations.isDefault())
        {
            data.put(GeckoAnimationsConfig.DATA_KEY, this.geckoAnimations.toData());
        }

        for (Map.Entry<String, ActionConfig> entry : this.actions.entrySet())
        {
            if (entry.getValue().isDefault())
            {
                data.putString(entry.getKey(), entry.getValue().name);
            }
            else
            {
                data.put(entry.getKey(), entry.getValue().toData());
            }
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.actions.clear();
        this.geckoAnimations = new GeckoAnimationsConfig();

        if (data.has(GeckoAnimationsConfig.DATA_KEY, BaseType.TYPE_MAP))
        {
            this.geckoAnimations.fromData(data.getMap(GeckoAnimationsConfig.DATA_KEY));
        }

        for (Map.Entry<String, BaseType> entry : data)
        {
            if (entry.getKey().equals(GeckoAnimationsConfig.DATA_KEY))
            {
                continue;
            }

            if (entry.getValue().isMap())
            {
                ActionConfig action = new ActionConfig();

                action.fromData(entry.getValue().asMap());
                this.actions.put(entry.getKey(), action);
            }
            else if (entry.getValue().isString())
            {
                ActionConfig action = new ActionConfig();

                action.name = entry.getValue().asString();

                this.actions.put(entry.getKey(), action);
            }
        }
    }
}
