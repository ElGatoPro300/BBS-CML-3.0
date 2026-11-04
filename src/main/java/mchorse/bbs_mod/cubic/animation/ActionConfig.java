package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Objects;

public class ActionConfig implements IMapSerializable
{
    public String name = "";
    public boolean loop = true;
    public float speed = 1;
    public float fade = 5;
    public int tick = 0;
    public float fadeOut = -1F;
    public boolean smooth;
    public boolean interruptible = true;
    public int priority = -1;
    public String syncGroup = "";
    public String bones = "";

    public ActionConfig()
    {}

    public ActionConfig(String name)
    {
        this.name = name;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof ActionConfig)
        {
            ActionConfig config = (ActionConfig) obj;

            return Objects.equals(this.name, config.name)
                && this.loop == config.loop
                && this.speed == config.speed
                && this.fade == config.fade
                && this.tick == config.tick
                && this.fadeOut == config.fadeOut && this.smooth == config.smooth
                && this.interruptible == config.interruptible && this.priority == config.priority
                && this.syncGroup.equals(config.syncGroup) && this.bones.equals(config.bones);
        }

        return false;
    }

    public ActionConfig copy()
    {
        ActionConfig config = new ActionConfig(this.name);

        config.loop = this.loop;
        config.speed = this.speed;
        config.fade = this.fade;
        config.tick = this.tick;
        config.fadeOut = this.fadeOut;
        config.smooth = this.smooth;
        config.interruptible = this.interruptible;
        config.priority = this.priority;
        config.syncGroup = this.syncGroup;
        config.bones = this.bones;

        return config;
    }

    public boolean isDefault(String key)
    {
        return this.isDefault() && this.name.equals(key);
    }

    public boolean isDefault()
    {
        return this.loop && this.speed == 1 && this.fade == 5 && this.tick == 0
            && this.fadeOut == -1F && !this.smooth && this.interruptible
            && this.priority == -1 && this.syncGroup.isEmpty() && this.bones.isEmpty();
    }

    @Override
    public void toData(MapType data)
    {
        data.putString("name", this.name);
        data.putBool("loop", this.loop);
        data.putFloat("speed", this.speed);
        data.putFloat("fade", this.fade);
        data.putInt("tick", this.tick);
        data.putFloat("fade_out", this.fadeOut);
        data.putBool("smooth", this.smooth);
        data.putBool("interruptible", this.interruptible);
        data.putInt("priority", this.priority);
        data.putString("sync_group", this.syncGroup);
        data.putString("bones", this.bones);
    }

    @Override
    public void fromData(MapType data)
    {
        this.name = data.getString("name");
        this.loop = data.getBool("loop", true);
        this.speed = data.getFloat("speed", 1F);
        this.fade = Math.max(0F, data.getFloat("fade", 5F));
        this.tick = data.getInt("tick");
        this.fadeOut = data.getFloat("fade_out", -1F);
        this.smooth = data.getBool("smooth");
        this.interruptible = data.getBool("interruptible", true);
        this.priority = data.getInt("priority", -1);
        this.syncGroup = data.getString("sync_group");
        this.bones = data.getString("bones");
    }
}
