package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.CollectionUtils;

/**
 * Ordered list of {@link ModifierReplayBinding} for scope
 * {@link ModifierScope#REPLAY}. Index 0 is top of the inspector list (future
 * remapper “first wins”; Shake overlays remain additive regardless of order).
 */
public class ModifierReplayBindings extends ValueList<ModifierReplayBinding>
{
    public ModifierReplayBindings(String id)
    {
        super(id);
    }

    public int size()
    {
        return this.list.size();
    }

    public ModifierReplayBinding findByBindingId(String bindingId)
    {
        if (bindingId == null || bindingId.isEmpty())
        {
            return null;
        }

        for (ModifierReplayBinding binding : this.list)
        {
            if (bindingId.equals(binding.bindingId.get()))
            {
                return binding;
            }
        }

        return null;
    }

    public void addBinding(ModifierReplayBinding binding)
    {
        this.addBinding(this.list.size(), binding);
    }

    public void addBinding(int index, ModifierReplayBinding binding)
    {
        if (binding == null || this.list.contains(binding))
        {
            return;
        }

        this.preNotify();

        if (this.findByBindingId(binding.bindingId.get()) != null)
        {
            binding.regenerateBindingId();
        }

        this.add(index, binding);
        this.sync();
        this.postNotify();
    }

    public void removeBinding(ModifierReplayBinding binding)
    {
        if (binding == null || !this.list.contains(binding))
        {
            return;
        }

        this.preNotify();
        this.list.remove(binding);
        this.sync();
        this.postNotify();
    }

    public void moveBinding(int from, int to)
    {
        if (from == to
            || !CollectionUtils.inRange(this.list, from)
            || !CollectionUtils.inRange(this.list, to))
        {
            return;
        }

        this.preNotify();
        this.list.add(to, this.list.remove(from));
        this.sync();
        this.postNotify();
    }

    @Override
    protected ModifierReplayBinding create(String id)
    {
        return new ModifierReplayBinding(id);
    }
}
