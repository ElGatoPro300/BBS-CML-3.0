package mchorse.bbs_mod.actions.values;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** Sparse slot mutations retain both sides for conflict-aware interactive playback. */
public final class InventoryChanges extends ValueList<InventoryChanges.Slot>
{
    public InventoryChanges(String id)
    {
        super(id);
    }

    @Override
    protected Slot create(String id)
    {
        return new Slot(id);
    }

    public static final class Slot extends ValueGroup
    {
        public final ValueInt index = new ValueInt("slot", 0, 0, 40);
        public final ValueItemStack before = new ValueItemStack("before");
        public final ValueItemStack after = new ValueItemStack("after");

        public Slot(String id)
        {
            super(id);
            this.add(this.index);
            this.add(this.before);
            this.add(this.after);
        }
    }
}
