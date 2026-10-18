package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Timeline read model: form stack then context stack (4i asymmetric ownership).
 * Cross-region drag transfers ownership between stacks (4l-b). Context entries
 * whose {@code instanceId} already exists on the form stack are omitted (same
 * skip as {@code ModifierPosePlayback}) so visual order matches evaluation order.
 */
public class ModifierTrackListModel
{
    public record Entry(Modifier modifier, ModifierTrackOwnership ownership)
    {
    }

    private ModifierStack formStack;
    private ModifierStack contextStack;
    private List<ModifierTrackRegion> regions = List.of();

    public void bind(ModifierStack formStack, ModifierStack contextStack)
    {
        this.formStack = formStack;
        this.contextStack = contextStack;
    }

    /**
     * Nested body-part regions, in display order (between the form and the
     * context tracks). They are not part of {@link #getEntries()}, so concat
     * indices and reordering keep working on the form and context stacks only.
     */
    public void bindRegions(List<ModifierTrackRegion> regions)
    {
        this.regions = regions == null ? List.of() : regions;
    }

    public List<ModifierTrackRegion> getRegions()
    {
        return this.regions;
    }

    /**
     * Every visible modifier: form, context and nested regions.
     */
    public List<Entry> getAllEntries()
    {
        List<Entry> all = new ArrayList<>(this.getEntries());

        for (ModifierTrackRegion region : this.regions)
        {
            for (Modifier modifier : region.stack().getAllTyped())
            {
                all.add(new Entry(modifier, ModifierTrackOwnership.NESTED));
            }
        }

        return all;
    }

    /**
     * Form that owns {@code instanceId}: the nested form for a region modifier,
     * else {@code fallback} (the replay root form).
     */
    public Form ownerFormOf(String instanceId, Form fallback)
    {
        ModifierTrackRegion region = this.regionOf(instanceId);

        return region == null ? fallback : region.owner();
    }

    /**
     * Prefix of the nested region that holds {@code instanceId}, or an empty
     * string for form / context / unknown tracks.
     */
    public String regionPrefixOf(String instanceId)
    {
        ModifierTrackRegion region = this.regionOf(instanceId);

        return region == null ? "" : region.prefix();
    }

    public int regionOrdinal(String prefix)
    {
        for (int i = 0; i < this.regions.size(); i++)
        {
            if (this.regions.get(i).prefix().equals(prefix))
            {
                return i;
            }
        }

        return -1;
    }

    public int regionSize(String prefix)
    {
        int ordinal = this.regionOrdinal(prefix);

        return ordinal < 0 ? 0 : this.regions.get(ordinal).stack().size();
    }

    public int indexInRegion(String prefix, String instanceId)
    {
        int ordinal = this.regionOrdinal(prefix);

        return ordinal < 0 ? -1 : this.indexOfInstance(this.regions.get(ordinal).stack(), instanceId);
    }

    /**
     * Reorders one nested stack. Tracks never leave their region.
     */
    public boolean moveInRegion(String prefix, int from, int to)
    {
        int ordinal = this.regionOrdinal(prefix);

        if (ordinal < 0)
        {
            return false;
        }

        ModifierStack stack = this.regions.get(ordinal).stack();

        if (from < 0 || to < 0 || from >= stack.size() || to >= stack.size() || from == to)
        {
            return false;
        }

        stack.moveModifier(from, to);

        return true;
    }

    public int entryCount()
    {
        return this.getEntries().size();
    }

    public int visualIndexOf(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return -1;
        }

        List<Entry> entries = this.getEntries();

        for (int i = 0; i < entries.size(); i++)
        {
            if (instanceId.equals(entries.get(i).modifier().instanceId.get()))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * Moves the concat entry at {@code fromVisual} to {@code toVisual}. Ownership
     * follows the pre-removal drop index ({@code toVisual < formSize} → form,
     * else context). Crossing the boundary transfers the instance between stacks
     * (keyframe channels kept by instanceId). Empty opposite stack: use
     * promote/demote; drag stays within the non-empty region. Display remains
     * form-then-context after commit. Intra-stack moves use
     * {@link ModifierStack#moveModifier}; cross-boundary uses replace-all.
     */
    public boolean moveVisual(int fromVisual, int toVisual)
    {
        List<Entry> entries = this.getEntries();
        int n = entries.size();

        if (fromVisual < 0 || fromVisual >= n || toVisual < 0 || toVisual >= n || fromVisual == toVisual)
        {
            return false;
        }

        if (this.formStack == null && this.contextStack == null)
        {
            return false;
        }

        List<Entry> working = new ArrayList<>(entries);
        Entry moved = working.remove(fromVisual);
        int insert = fromVisual < toVisual ? Math.min(toVisual, working.size()) : toVisual;

        working.add(insert, moved);

        /*
         * Ownership from the pre-removal drop index: slots [0, formSize) are
         * form; [formSize, n) are context. formSize is the visible form prefix
         * (all form entries are listed).
         */
        int formSize = this.size(this.formStack);
        ModifierTrackOwnership movedOwn;

        if (this.contextStack == null)
        {
            movedOwn = ModifierTrackOwnership.FORM;
        }
        else if (this.formStack == null)
        {
            movedOwn = ModifierTrackOwnership.CONTEXT;
        }
        else
        {
            movedOwn = toVisual < formSize
                ? ModifierTrackOwnership.FORM
                : ModifierTrackOwnership.CONTEXT;
        }

        String movedId = moved.modifier().instanceId.get();
        List<Modifier> newForm = new ArrayList<>();
        List<Modifier> newContext = new ArrayList<>();

        for (Entry entry : working)
        {
            boolean isMoved = movedId.equals(entry.modifier().instanceId.get());
            ModifierTrackOwnership own = isMoved ? movedOwn : entry.ownership();

            if (own == ModifierTrackOwnership.FORM)
            {
                newForm.add(entry.modifier());
            }
            else
            {
                newContext.add(entry.modifier());
            }
        }

        if (this.sameOrder(this.formStack, newForm) && this.sameOrder(this.contextStack, newContext))
        {
            return false;
        }

        /* Intra-stack: one moveModifier notify pair instead of clear+readd. */
        if (moved.ownership() == movedOwn)
        {
            if (movedOwn == ModifierTrackOwnership.FORM
                && this.formStack != null
                && this.sameOrder(this.contextStack, newContext))
            {
                return this.moveWithinStack(this.formStack, movedId, newForm);
            }

            if (movedOwn == ModifierTrackOwnership.CONTEXT
                && this.contextStack != null
                && this.sameOrder(this.formStack, newForm))
            {
                return this.moveWithinStack(this.contextStack, movedId, newContext);
            }
        }

        if (this.formStack != null)
        {
            this.replaceOrder(this.formStack, newForm);
        }

        if (this.contextStack != null)
        {
            /* Drops context rows shadowed by form (dead at playback anyway). */
            this.replaceOrder(this.contextStack, newContext);
        }

        return true;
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
        if (ownership == null || ownership == ModifierTrackOwnership.NESTED)
        {
            return null;
        }

        return ownership == ModifierTrackOwnership.CONTEXT ? this.contextStack : this.formStack;
    }

    /**
     * Visible tracks: all form modifiers, then context modifiers not already
     * present on the form stack by {@code instanceId}.
     */
    public List<Entry> getEntries()
    {
        List<Entry> entries = new ArrayList<>();

        this.append(entries, this.formStack, ModifierTrackOwnership.FORM, null);
        this.append(entries, this.contextStack, ModifierTrackOwnership.CONTEXT, this.formStack);

        return entries;
    }

    public boolean isEmpty()
    {
        return this.getEntries().isEmpty() && this.regions.isEmpty();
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

        return this.regionOf(instanceId) == null ? null : ModifierTrackOwnership.NESTED;
    }

    public Modifier findModifier(String instanceId)
    {
        Modifier form = this.find(this.formStack, instanceId);

        if (form != null)
        {
            return form;
        }

        Modifier context = this.find(this.contextStack, instanceId);

        if (context != null)
        {
            return context;
        }

        ModifierTrackRegion region = this.regionOf(instanceId);

        return region == null ? null : region.stack().findByInstanceId(instanceId);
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

        for (ModifierTrackRegion region : this.regions)
        {
            builder.append("NESTED:").append(region.prefix()).append(':');

            for (Modifier modifier : region.stack().getAllTyped())
            {
                builder.append(modifier.instanceId.get()).append(',');
            }

            builder.append('\n');
        }

        return builder.toString();
    }

    private boolean moveWithinStack(ModifierStack stack, String movedId, List<Modifier> newOrder)
    {
        int from = this.indexOfInstance(stack, movedId);
        int to = -1;

        for (int i = 0; i < newOrder.size(); i++)
        {
            if (movedId.equals(newOrder.get(i).instanceId.get()))
            {
                to = i;

                break;
            }
        }

        if (from < 0 || to < 0 || from == to)
        {
            return false;
        }

        List<Modifier> predicted = new ArrayList<>(stack.getAllTyped());

        if (from >= predicted.size() || to > predicted.size())
        {
            this.replaceOrder(stack, newOrder);

            return true;
        }

        predicted.add(to, predicted.remove(from));

        if (!this.listEquals(predicted, newOrder))
        {
            /* Not a single-element relocation — fall back to full replace. */
            this.replaceOrder(stack, newOrder);

            return true;
        }

        stack.moveModifier(from, to);

        return true;
    }

    private boolean listEquals(List<Modifier> a, List<Modifier> b)
    {
        if (a.size() != b.size())
        {
            return false;
        }

        for (int i = 0; i < a.size(); i++)
        {
            if (a.get(i) != b.get(i))
            {
                return false;
            }
        }

        return true;
    }

    private int indexOfInstance(ModifierStack stack, String instanceId)
    {
        if (stack == null || instanceId == null)
        {
            return -1;
        }

        List<Modifier> all = stack.getAllTyped();

        for (int i = 0; i < all.size(); i++)
        {
            if (instanceId.equals(all.get(i).instanceId.get()))
            {
                return i;
            }
        }

        return -1;
    }

    private boolean collides(String instanceId)
    {
        return this.find(this.formStack, instanceId) != null
            || this.find(this.contextStack, instanceId) != null
            || this.regionOf(instanceId) != null;
    }

    private ModifierTrackRegion regionOf(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return null;
        }

        for (ModifierTrackRegion region : this.regions)
        {
            if (region.stack().findByInstanceId(instanceId) != null)
            {
                return region;
            }
        }

        return null;
    }

    private void append(
        List<Entry> entries,
        ModifierStack stack,
        ModifierTrackOwnership ownership,
        ModifierStack skipIfAlsoIn
    )
    {
        if (!this.hasModifiers(stack))
        {
            return;
        }

        for (Modifier modifier : stack.getAllTyped())
        {
            if (skipIfAlsoIn != null
                && skipIfAlsoIn.findByInstanceId(modifier.instanceId.get()) != null)
            {
                continue;
            }

            entries.add(new Entry(modifier, ownership));
        }
    }

    private boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
    }

    private int size(ModifierStack stack)
    {
        return stack == null ? 0 : stack.size();
    }

    private boolean sameOrder(ModifierStack stack, List<Modifier> order)
    {
        if (stack == null)
        {
            return order.isEmpty();
        }

        List<Modifier> current = stack.getAllTyped();

        if (current.size() != order.size())
        {
            return false;
        }

        for (int i = 0; i < order.size(); i++)
        {
            if (current.get(i) != order.get(i))
            {
                return false;
            }
        }

        return true;
    }

    private void replaceOrder(ModifierStack stack, List<Modifier> order)
    {
        List<Modifier> current = new ArrayList<>(stack.getAllTyped());

        for (Modifier modifier : current)
        {
            stack.removeModifier(modifier);
        }

        for (Modifier modifier : order)
        {
            stack.addModifier(modifier);
        }
    }

    private Modifier find(ModifierStack stack, String instanceId)
    {
        return stack == null ? null : stack.findByInstanceId(instanceId);
    }
}
