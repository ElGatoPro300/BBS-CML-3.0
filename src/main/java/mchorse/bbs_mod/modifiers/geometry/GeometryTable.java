package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilities;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapability;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * What the geometry modifiers of a form ask for in one frame, in stack order. None replaces another: the ones that reach the same bone add up (see
 * {@link GeometryChain}). Zero-UI.
 */
public final class GeometryTable
{
    /** The key the table of a form is read with; {@code null} there when no geometry modifier reaches the form. */
    public static final ModifierCapability<GeometryTable> CAPABILITY = ModifierCapabilities.register(
        "geometry", IGeometryModifier.class, GeometryTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeGeometry(new GeometryTarget(pass.form(), table, place.prefix()), env),
        ModifierCapabilities.unless(GeometryTable::isEmpty)
    );

    /**
     * @param modifier the instance id of the modifier it comes from
     * @param reach    the pieces of the form it acts on
     */
    public record Entry(String modifier, GeometryEffect effect, PieceReach reach)
    {}

    private final List<Entry> entries = new ArrayList<>();

    public void contribute(String modifier, GeometryEffect effect, PieceReach reach)
    {
        if (!reach.isNone())
        {
            this.entries.add(new Entry(modifier, effect, reach));
        }
    }

    public List<Entry> entries()
    {
        return Collections.unmodifiableList(this.entries);
    }

    /** @return the same with only what some modifiers ask for: this one when it is everything, and {@code null} for nothing */
    public GeometryTable only(Set<String> modifiers)
    {
        GeometryTable only = new GeometryTable();

        this.entries.stream().filter((entry) -> modifiers.contains(entry.modifier())).forEach(only.entries::add);

        return only.isEmpty() ? null : only.entries.size() == this.entries.size() ? this : only;
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    /** @return how far back the motion of the form has to be known, in ticks: what the effect that looks back the most needs, under 0 when none looks at it */
    public float motionWindow()
    {
        float window = -1F;

        for (Entry entry : this.entries)
        {
            window = Math.max(window, entry.effect().motionWindow());
        }

        return window;
    }
}
