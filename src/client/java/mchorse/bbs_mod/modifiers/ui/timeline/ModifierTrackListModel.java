package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierLockRules;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Timeline read model in evaluation order: the form stack with the anchored
 * context modifiers interleaved, then the rest of the context stack
 * ({@link ModifierEvaluationOrder}). Dragging never changes ownership: it
 * reorders the stack a track belongs to and rewrites context anchors so the
 * track keeps the visual position. Context entries whose {@code instanceId}
 * already exists on the form stack are omitted (same skip as playback).
 *
 * <p>With a family ({@link #setFamily}) the rows and their indices are only the ones of that family, while whatever looks a modifier up by
 * its id still finds the ones of both.</p>
 */
public class ModifierTrackListModel
{
    public record Entry(Modifier modifier, ModifierTrackOwnership ownership)
    {
    }

    private ModifierStack formStack;
    private ModifierStack contextStack;
    private List<ModifierTrackRegion> regions = List.of();
    private List<ModifierTrackRegion> allRegions = List.of();
    private ModifierFamily family;

    public void bind(ModifierStack formStack, ModifierStack contextStack)
    {
        this.formStack = formStack;
        this.contextStack = contextStack;
    }

    /** @param family the only modifiers that are rows, or {@code null} for all of them; it counts from the next {@link #bindRegions} */
    public void setFamily(ModifierFamily family)
    {
        this.family = family;
    }

    public ModifierFamily getFamily()
    {
        return this.family;
    }

    /**
     * Nested body-part regions, in display order (between the form and the
     * context tracks). They are not part of {@link #getEntries()}, so concat
     * indices and reordering keep working on the form and context stacks only.
     */
    public void bindRegions(List<ModifierTrackRegion> regions)
    {
        this.allRegions = regions == null ? List.of() : regions;
        this.regions = this.allRegions.stream().filter((region) -> !this.modifiersOf(region).isEmpty()).toList();
    }

    public List<ModifierTrackRegion> getRegions()
    {
        return this.regions;
    }

    /** The modifiers of a region that are rows. */
    public List<Modifier> modifiersOf(ModifierTrackRegion region)
    {
        return ModifierFamily.filter(region.stack().getAllTyped(), this.family);
    }

    /**
     * Every visible modifier: form, context and nested regions.
     */
    public List<Entry> getAllEntries()
    {
        List<Entry> all = new ArrayList<>(this.getEntries());

        for (ModifierTrackRegion region : this.regions)
        {
            for (Modifier modifier : this.modifiersOf(region))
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

        return ordinal < 0 ? 0 : this.modifiersOf(this.regions.get(ordinal)).size();
    }

    public int indexInRegion(String prefix, String instanceId)
    {
        int ordinal = this.regionOrdinal(prefix);

        return ordinal < 0 ? -1 : this.indexOfInstance(this.modifiersOf(this.regions.get(ordinal)), instanceId);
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
        List<Modifier> rows = this.modifiersOf(this.regions.get(ordinal));

        if (from < 0 || to < 0 || from >= rows.size() || to >= rows.size() || from == to)
        {
            return false;
        }

        if (!ModifierLockRules.allowsMove(rows, from, to))
        {
            return false;
        }

        List<Modifier> all = stack.getAllTyped();

        stack.moveModifier(this.indexOfInstance(all, rows.get(from).instanceId.get()), this.indexOfInstance(all, rows.get(to).instanceId.get()));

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
     * Moves the entry at {@code fromVisual} so it ends at {@code toVisual}.
     * Ownership never changes: a form track reorders the form stack only when it
     * passes other form tracks; a context track is re-anchored to the form
     * track right below it. Context tracks that a form track passes are
     * re-anchored too, so they keep their visual position. Context-stack order
     * is renormalised to the visual order.
     */
    public boolean moveVisual(int fromVisual, int toVisual)
    {
        List<Entry> shown = this.getEntries();
        int n = shown.size();

        if (fromVisual < 0 || fromVisual >= n || toVisual < 0 || toVisual >= n || fromVisual == toVisual)
        {
            return false;
        }

        if (this.formStack == null && this.contextStack == null)
        {
            return false;
        }

        List<Modifier> visual = new ArrayList<>();

        for (Entry entry : shown)
        {
            visual.add(entry.modifier());
        }

        if (!ModifierLockRules.allowsMove(visual, fromVisual, toVisual))
        {
            return false;
        }

        /* The stacks hold both families: the row goes to the place the other one has in the whole order */
        List<Entry> entries = this.allEntries();
        int to = this.indexOfEntry(entries, shown.get(toVisual).modifier().instanceId.get());
        List<Entry> working = new ArrayList<>(entries);
        Entry moved = working.remove(this.indexOfEntry(entries, shown.get(fromVisual).modifier().instanceId.get()));

        working.add(to, moved);

        String movedId = moved.modifier().instanceId.get();
        List<Modifier> newForm = new ArrayList<>();
        List<Modifier> newContext = new ArrayList<>();

        for (Entry entry : working)
        {
            (entry.ownership() == ModifierTrackOwnership.FORM ? newForm : newContext).add(entry.modifier());
        }

        boolean changed = false;

        if (this.formStack != null && !this.sameOrder(this.formStack, newForm))
        {
            changed |= this.moveWithinStack(this.formStack, movedId, newForm);
        }

        if (this.contextStack != null)
        {
            changed |= this.reanchor(entries, working, movedId);

            if (!this.sameOrder(this.contextStack, newContext))
            {
                changed |= this.moveWithinStack(this.contextStack, movedId, newContext);
            }
        }

        return changed;
    }

    /**
     * Rewrites the anchors of the moved context track and of every context
     * track whose neighbouring form track changed.
     */
    private boolean reanchor(List<Entry> before, List<Entry> after, String movedId)
    {
        boolean changed = false;

        for (int i = 0; i < after.size(); i++)
        {
            Entry entry = after.get(i);

            if (entry.ownership() != ModifierTrackOwnership.CONTEXT)
            {
                continue;
            }

            String id = entry.modifier().instanceId.get();
            String next = this.neighbourForm(after, i, 1);

            if (!id.equals(movedId) && next.equals(this.neighbourForm(before, this.indexOfEntry(before, id), 1)))
            {
                continue;
            }

            changed |= this.setAnchors(entry.modifier(), next, this.neighbourForm(after, i, -1));
        }

        return changed;
    }

    private boolean setAnchors(Modifier modifier, String runsBefore, String runsAfter)
    {
        boolean changed = false;

        if (!runsBefore.equals(modifier.runsBefore.get()))
        {
            modifier.runsBefore.set(runsBefore);
            changed = true;
        }

        if (!runsAfter.equals(modifier.runsAfter.get()))
        {
            modifier.runsAfter.set(runsAfter);
            changed = true;
        }

        return changed;
    }

    /**
     * Instance id of the nearest form track below ({@code step} 1) or above
     * (-1) the entry, or an empty string.
     */
    private String neighbourForm(List<Entry> list, int index, int step)
    {
        for (int i = index + step; i >= 0 && i < list.size(); i += step)
        {
            if (list.get(i).ownership() == ModifierTrackOwnership.FORM)
            {
                return list.get(i).modifier().instanceId.get();
            }
        }

        return "";
    }

    private int indexOfEntry(List<Entry> list, String instanceId)
    {
        for (int i = 0; i < list.size(); i++)
        {
            if (instanceId.equals(list.get(i).modifier().instanceId.get()))
            {
                return i;
            }
        }

        return -1;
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
     * Visible tracks in evaluation order: form modifiers with the anchored
     * context modifiers between them, then the remaining context modifiers.
     */
    public List<Entry> getEntries()
    {
        List<Entry> entries = this.allEntries();

        if (this.family != null)
        {
            entries.removeIf((entry) -> !this.family.has(entry.modifier()));
        }

        return entries;
    }

    /** The tracks of both families. */
    private List<Entry> allEntries()
    {
        ModifierEvaluationOrder.Split split = this.split();
        Set<Modifier> formSet = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Entry> entries = new ArrayList<>();

        if (this.formStack != null)
        {
            formSet.addAll(this.formStack.getAllTyped());
        }

        for (Modifier modifier : split.head())
        {
            entries.add(new Entry(
                modifier, formSet.contains(modifier) ? ModifierTrackOwnership.FORM : ModifierTrackOwnership.CONTEXT
            ));
        }

        for (Modifier modifier : split.tail())
        {
            entries.add(new Entry(modifier, ModifierTrackOwnership.CONTEXT));
        }

        return entries;
    }

    /**
     * Index in {@link #getEntries()} where the nested body-part regions sit:
     * after the form stack (and its anchored context tracks), before the
     * context tracks that run last.
     */
    public int regionSlot()
    {
        return ModifierFamily.filter(this.split().head(), this.family).size();
    }

    private ModifierEvaluationOrder.Split split()
    {
        return ModifierEvaluationOrder.split(
            this.formStack == null ? null : this.formStack.getAllTyped(),
            this.contextStack == null ? null : this.contextStack.getAllTyped()
        );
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

    /** @return the modifiers of both families, also the ones of the body parts, for what refers to another one of the stack */
    public List<Modifier> getAllModifiers()
    {
        List<Modifier> all = new ArrayList<>();

        this.allEntries().forEach((entry) -> all.add(entry.modifier()));
        this.allRegions.forEach((region) -> all.addAll(region.stack().getAllTyped()));

        return all;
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

    /** The text of the type that changes with the tracks it shows (see {@link IModifierType#dopeLayoutKey}). */
    private static String layoutKey(Modifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type == null ? "" : type.dopeLayoutKey(modifier);
    }

    /**
     * Order fingerprint for cheap change detection (ownership + instance ids + the tracks a type shows).
     */
    public String orderFingerprint()
    {
        StringBuilder builder = new StringBuilder();

        builder.append(this.family).append('\n');

        for (Entry entry : this.getEntries())
        {
            builder.append(entry.ownership().name()).append(':')
                .append(entry.modifier().instanceId.get()).append(':').append(layoutKey(entry.modifier())).append('\n');
        }

        for (ModifierTrackRegion region : this.regions)
        {
            builder.append("NESTED:").append(region.prefix()).append(':');

            for (Modifier modifier : this.modifiersOf(region))
            {
                builder.append(modifier.instanceId.get()).append(':').append(layoutKey(modifier)).append(',');
            }

            builder.append('\n');
        }

        return builder.toString();
    }

    private boolean moveWithinStack(ModifierStack stack, String movedId, List<Modifier> newOrder)
    {
        int from = this.indexOfInstance(stack.getAllTyped(), movedId);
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

    private int indexOfInstance(List<Modifier> all, String instanceId)
    {
        if (instanceId == null)
        {
            return -1;
        }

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

        for (ModifierTrackRegion region : this.allRegions)
        {
            if (region.stack().findByInstanceId(instanceId) != null)
            {
                return region;
            }
        }

        return null;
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
