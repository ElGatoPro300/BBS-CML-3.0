package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Timeline read model: form stack then context stack (4i asymmetric ownership).
 */
public class ModifierTrackListModel
{
    public record Entry(Modifier modifier, ModifierTrackOwnership ownership)
    {
    }

    private ModifierStack formStack;
    private ModifierStack contextStack;

    public void bind(ModifierStack formStack, ModifierStack contextStack)
    {
        this.formStack = formStack;
        this.contextStack = contextStack;
    }

    public ModifierStack getFormStack()
    {
        return this.formStack;
    }

    public ModifierStack getContextStack()
    {
        return this.contextStack;
    }

    public ModifierStack getStack(ModifierTrackOwnership ownership)
    {
        if (ownership == null)
        {
            return null;
        }

        return ownership == ModifierTrackOwnership.CONTEXT ? this.contextStack : this.formStack;
    }

    public List<Entry> getEntries()
    {
        List<Entry> entries = new ArrayList<>();

        this.append(entries, this.formStack, ModifierTrackOwnership.FORM);
        this.append(entries, this.contextStack, ModifierTrackOwnership.CONTEXT);

        return entries;
    }

    public boolean isEmpty()
    {
        return !this.hasModifiers(this.formStack) && !this.hasModifiers(this.contextStack);
    }

    public ModifierTrackOwnership ownershipOf(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return null;
        }

        if (this.find(this.formStack, instanceId) != null)
        {
            return ModifierTrackOwnership.FORM;
        }

        if (this.find(this.contextStack, instanceId) != null)
        {
            return ModifierTrackOwnership.CONTEXT;
        }

        return null;
    }

    public Modifier findModifier(String instanceId)
    {
        Modifier form = this.find(this.formStack, instanceId);

        if (form != null)
        {
            return form;
        }

        return this.find(this.contextStack, instanceId);
    }

    /**
     * Regenerate until instance id is unique across form + context stacks.
     */
    public void ensureUniqueInstanceId(Modifier modifier)
    {
        if (modifier == null)
        {
            return;
        }

        while (this.collides(modifier.instanceId.get()))
        {
            modifier.regenerateInstanceId();
        }
    }

    /**
     * Order fingerprint for cheap change detection (ownership + instance ids).
     */
    public String orderFingerprint()
    {
        StringBuilder builder = new StringBuilder();

        for (Entry entry : this.getEntries())
        {
            builder.append(entry.ownership().name()).append(':')
                .append(entry.modifier().instanceId.get()).append('\n');
        }

        return builder.toString();
    }

    private boolean collides(String instanceId)
    {
        return this.find(this.formStack, instanceId) != null
            || this.find(this.contextStack, instanceId) != null;
    }

    private void append(List<Entry> entries, ModifierStack stack, ModifierTrackOwnership ownership)
    {
        if (!this.hasModifiers(stack))
        {
            return;
        }

        for (Modifier modifier : stack.getAllTyped())
        {
            entries.add(new Entry(modifier, ownership));
        }
    }

    private boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
    }

    private Modifier find(ModifierStack stack, String instanceId)
    {
        return stack == null ? null : stack.findByInstanceId(instanceId);
    }
}
