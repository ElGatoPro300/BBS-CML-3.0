package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Objects;

/**
 * The fields of one action slot that an Action Overlay overrides. A field that is {@code null} is not marked: the layer
 * below decides it. A field that is set is marked, even when it equals the default (so a value the model changed can be forced
 * back). Only marked fields are written, so the presence of a key in the data is the mark.
 *
 * <p>An empty name is a mark too: it switches the slot off (no animation), as an empty name does in {@link ActionConfig}.</p>
 */
public class ActionConfigPatch implements IMapSerializable
{
    public String name;
    public Boolean loop;
    public Float speed;
    public Float fade;
    public Integer tick;
    public Float fadeOut;
    public Boolean smooth;
    public Boolean interruptible;
    public Integer priority;
    public String syncGroup;
    public String bones;
    /** Whether the slot is overridden. Off keeps every mark and value but applies none of them (the layers below decide the slot). */
    public boolean active = true;

    /** Whether no field is marked: the patch changes nothing. */
    public boolean isEmpty()
    {
        return this.name == null && this.loop == null && this.speed == null && this.fade == null && this.tick == null
            && this.fadeOut == null && this.smooth == null && this.interruptible == null && this.priority == null
            && this.syncGroup == null && this.bones == null;
    }

    /** Writes the marked fields over {@code config}; the rest is left as it is. */
    public void applyTo(ActionConfig config)
    {
        if (this.name != null)
        {
            config.name = this.name;
        }

        if (this.loop != null)
        {
            config.loop = this.loop;
        }

        if (this.speed != null)
        {
            config.speed = this.speed;
        }

        if (this.fade != null)
        {
            /* The same floor as when a config is read from data */
            config.fade = Math.max(0F, this.fade);
        }

        if (this.tick != null)
        {
            config.tick = this.tick;
        }

        if (this.fadeOut != null)
        {
            config.fadeOut = this.fadeOut;
        }

        if (this.smooth != null)
        {
            config.smooth = this.smooth;
        }

        if (this.interruptible != null)
        {
            config.interruptible = this.interruptible;
        }

        if (this.priority != null)
        {
            config.priority = this.priority;
        }

        if (this.syncGroup != null)
        {
            config.syncGroup = this.syncGroup;
        }

        if (this.bones != null)
        {
            config.bones = this.bones;
        }
    }

    /** Writes the marked fields of {@code upper} over this patch: the upper one wins on what it marks. */
    public void overlay(ActionConfigPatch upper)
    {
        this.name = upper.name != null ? upper.name : this.name;
        this.loop = upper.loop != null ? upper.loop : this.loop;
        this.speed = upper.speed != null ? upper.speed : this.speed;
        this.fade = upper.fade != null ? upper.fade : this.fade;
        this.tick = upper.tick != null ? upper.tick : this.tick;
        this.fadeOut = upper.fadeOut != null ? upper.fadeOut : this.fadeOut;
        this.smooth = upper.smooth != null ? upper.smooth : this.smooth;
        this.interruptible = upper.interruptible != null ? upper.interruptible : this.interruptible;
        this.priority = upper.priority != null ? upper.priority : this.priority;
        this.syncGroup = upper.syncGroup != null ? upper.syncGroup : this.syncGroup;
        this.bones = upper.bones != null ? upper.bones : this.bones;
        this.active = upper.active;
    }

    public ActionConfigPatch copy()
    {
        ActionConfigPatch patch = new ActionConfigPatch();

        patch.overlay(this);

        return patch;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (obj instanceof ActionConfigPatch patch)
        {
            return Objects.equals(this.name, patch.name) && Objects.equals(this.loop, patch.loop)
                && Objects.equals(this.speed, patch.speed) && Objects.equals(this.fade, patch.fade)
                && Objects.equals(this.tick, patch.tick) && Objects.equals(this.fadeOut, patch.fadeOut)
                && Objects.equals(this.smooth, patch.smooth) && Objects.equals(this.interruptible, patch.interruptible)
                && Objects.equals(this.priority, patch.priority) && Objects.equals(this.syncGroup, patch.syncGroup)
                && Objects.equals(this.bones, patch.bones) && this.active == patch.active;
        }

        return false;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.name, this.loop, this.speed, this.fade, this.tick, this.fadeOut, this.smooth,
            this.interruptible, this.priority, this.syncGroup, this.bones, this.active);
    }

    @Override
    public void toData(MapType data)
    {
        if (this.name != null)
        {
            data.putString("name", this.name);
        }

        if (this.loop != null)
        {
            data.putBool("loop", this.loop);
        }

        if (this.speed != null)
        {
            data.putFloat("speed", this.speed);
        }

        if (this.fade != null)
        {
            data.putFloat("fade", this.fade);
        }

        if (this.tick != null)
        {
            data.putInt("tick", this.tick);
        }

        if (this.fadeOut != null)
        {
            data.putFloat("fade_out", this.fadeOut);
        }

        if (this.smooth != null)
        {
            data.putBool("smooth", this.smooth);
        }

        if (this.interruptible != null)
        {
            data.putBool("interruptible", this.interruptible);
        }

        if (this.priority != null)
        {
            data.putInt("priority", this.priority);
        }

        if (this.syncGroup != null)
        {
            data.putString("sync_group", this.syncGroup);
        }

        if (this.bones != null)
        {
            data.putString("bones", this.bones);
        }

        /* Written only when off: a slot that is on is stored as it always was */
        if (!this.active)
        {
            data.putBool("active", false);
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.name = data.has("name") ? data.getString("name") : null;
        this.loop = data.has("loop") ? data.getBool("loop") : null;
        this.speed = data.has("speed") ? data.getFloat("speed") : null;
        this.fade = data.has("fade") ? data.getFloat("fade") : null;
        this.tick = data.has("tick") ? data.getInt("tick") : null;
        this.fadeOut = data.has("fade_out") ? data.getFloat("fade_out") : null;
        this.smooth = data.has("smooth") ? data.getBool("smooth") : null;
        this.interruptible = data.has("interruptible") ? data.getBool("interruptible") : null;
        this.priority = data.has("priority") ? data.getInt("priority") : null;
        this.syncGroup = data.has("sync_group") ? data.getString("sync_group") : null;
        this.bones = data.has("bones") ? data.getString("bones") : null;
        this.active = data.getBool("active", true);
    }
}
