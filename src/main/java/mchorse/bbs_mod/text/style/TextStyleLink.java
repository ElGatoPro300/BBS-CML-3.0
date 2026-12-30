package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Ties a text to a saved style. The text always has its own copy of the values, which it is drawn with, so it looks the same where the
 * library does not have the style. The copy is written again when the style changes.
 */
public final class TextStyleLink
{
    /** The name of the style, or an empty text for none. */
    public final ValueString name;

    private final Slot<String> font;
    private final Map<TextStyleField<?>, Slot<?>> slots = new LinkedHashMap<>();
    /** What the copy was written with. */
    private SavedTextStyle applied;
    private String appliedName = "";

    /** Where a text keeps a property. What it writes is not an edit of the user. */
    public record Slot<T>(Supplier<T> reader, Consumer<T> writer)
    {}

    public TextStyleLink(String id, Slot<String> font)
    {
        this.name = new ValueString(id, "");
        this.name.invisible();
        this.font = font;
    }

    public <T> void add(TextStyleField<T> field, Supplier<T> reader, Consumer<T> writer)
    {
        /* How far a text is in its animations is only of that text */
        if (TextStyleFields.SAVED.contains(field))
        {
            this.slots.put(field, new Slot<>(reader, writer));
        }
    }

    public boolean isLinked(TextStyleLibrary library)
    {
        return library != null && library.get(this.name.get()) != null;
    }

    /** Changes the style, as a part of an edit of all of the text: its look changes with it. */
    public void pick(String name, TextStyleLibrary library)
    {
        this.name.setDirect(name);
        this.update(library);
    }

    /** Takes the style again if it is not the one the text has. Called before the text is drawn. */
    public void update(TextStyleLibrary library)
    {
        String name = this.name.get();
        SavedTextStyle saved = library == null ? null : library.get(name);

        if (saved == null)
        {
            this.applied = null;
            this.appliedName = "";
        }
        else if (saved != this.applied || !name.equals(this.appliedName))
        {
            this.applied = saved;
            this.appliedName = name;
            this.font.writer().accept(saved.font());
            this.slots.forEach((field, slot) -> this.write(field, slot, saved.style()));
        }
    }

    private <T> void write(TextStyleField<?> field, Slot<T> slot, TextStyle style)
    {
        if (style.has(field))
        {
            slot.writer().accept(this.copy(style, field));
        }
    }

    /** Colors can be changed in place. */
    @SuppressWarnings("unchecked")
    private <T> T copy(TextStyle style, TextStyleField<?> field)
    {
        Object value = style.get(field);

        return (T) (value instanceof Color color ? color.copy() : value);
    }

    /** Puts what the user changed in the text into its style, for all the texts that have it. Called by the editor of the text. */
    public void publish(TextStyleLibrary library)
    {
        this.update(library);

        if (this.applied != null)
        {
            SavedTextStyle current = this.capture(this.applied.style());

            if (!current.looksAs(this.applied))
            {
                library.put(this.name.get(), current);
                this.applied = current;
            }
        }
    }

    /** @param base has the properties that this text does not have */
    public SavedTextStyle capture(TextStyle base)
    {
        TextStyle style = base.copy();

        this.slots.forEach((field, slot) -> style.set(field, slot.reader().get()));

        TextStyle copied = new TextStyle();

        style.getFields().forEach((field) -> copied.set(field, this.copy(style, field)));

        return new SavedTextStyle(this.font.reader().get(), copied);
    }
}
