package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The value of one key of an Action Overlay: for each action slot, the patch of the fields it overrides. A slot that is absent
 * is {@code <none>} (the layer below rules); a slot that is present with an empty patch also changes nothing.
 */
public class ActionsOverlay implements IMapSerializable
{
    public final Map<String, ActionConfigPatch> slots = new LinkedHashMap<>();

    /** Whether no slot changes anything (a slot that is off changes nothing). */
    public boolean isEmpty()
    {
        for (ActionConfigPatch patch : this.slots.values())
        {
            if (patch.active && !patch.isEmpty())
            {
                return false;
            }
        }

        return true;
    }

    public ActionsOverlay copy()
    {
        ActionsOverlay overlay = new ActionsOverlay();

        for (Map.Entry<String, ActionConfigPatch> entry : this.slots.entrySet())
        {
            overlay.slots.put(entry.getKey(), entry.getValue().copy());
        }

        return overlay;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        return obj instanceof ActionsOverlay overlay && this.slots.equals(overlay.slots);
    }

    @Override
    public int hashCode()
    {
        return this.slots.hashCode();
    }

    @Override
    public void toData(MapType data)
    {
        for (Map.Entry<String, ActionConfigPatch> entry : this.slots.entrySet())
        {
            data.put(entry.getKey(), entry.getValue().toData());
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.slots.clear();

        for (Map.Entry<String, BaseType> entry : data)
        {
            if (entry.getValue().isMap())
            {
                ActionConfigPatch patch = new ActionConfigPatch();

                patch.fromData(entry.getValue().asMap());
                this.slots.put(entry.getKey(), patch);
            }
        }
    }
}
