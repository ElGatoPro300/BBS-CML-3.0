package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.modifiers.model.ModifierColor;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * The four keyed channels of a color of a modifier, for a control that changes all of them at once.
 *
 * @param prefix what the ids of their parameters start with, before {@code r}, {@code g}, {@code b} and {@code a}
 */
public record ModifierColorChannels(String prefix, ValueFloat r, ValueFloat g, ValueFloat b, ValueFloat a)
{
    /** Reads a parameter as it is now: with its keys, or the stored one. */
    @FunctionalInterface
    public interface Reader
    {
        float read(String param, ValueFloat stored);
    }

    /** Writes a parameter where it goes: a key, or the stored one. */
    @FunctionalInterface
    public interface Writer
    {
        void write(String param, ValueFloat stored, float value);
    }

    /** @return the color, packed ARGB */
    public int read(Reader reader)
    {
        return ModifierColor.pack(
            reader.read(this.prefix + "r", this.r), reader.read(this.prefix + "g", this.g),
            reader.read(this.prefix + "b", this.b), reader.read(this.prefix + "a", this.a)
        );
    }

    /** Writes a packed ARGB color; who calls makes one undo step of it. */
    public void write(int argb, Writer writer)
    {
        writer.write(this.prefix + "r", this.r, ModifierColor.red(argb));
        writer.write(this.prefix + "g", this.g, ModifierColor.green(argb));
        writer.write(this.prefix + "b", this.b, ModifierColor.blue(argb));
        writer.write(this.prefix + "a", this.a, ModifierColor.alpha(argb));
    }
}
