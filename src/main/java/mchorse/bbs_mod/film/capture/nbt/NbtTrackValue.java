package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;

import java.util.Objects;

/**
 * The value of a keyframe of the track of an NBT key: whether the key is in the NBT from that tick on
 * ({@code enabled}), and the value it has ({@code kind} and {@code payload}, as {@link NbtValueKind#toValue} gives
 * them). A keyframe that is not enabled says the key is absent; it keeps the last value the key had, so the editor
 * still shows it and the key can come back with its own.
 */
public record NbtTrackValue(boolean enabled, NbtValueKind kind, Object payload)
{
    public NbtTrackValue
    {
        kind = kind == null ? NbtValueKind.INT : kind;
        payload = payload == null ? kind.defaultPayload() : payload;
    }

    /** A present key with this NBT value. */
    public static NbtTrackValue of(BaseType value)
    {
        return new NbtTrackValue(true, NbtValueKind.of(value), NbtValueKind.toValue(value));
    }

    /** The same value, present or absent. */
    public NbtTrackValue with(boolean enabled)
    {
        return new NbtTrackValue(enabled, this.kind, this.payload);
    }

    /** The NBT value, or {@code null} when the key is absent or the payload cannot be one. */
    public BaseType toType()
    {
        return this.enabled ? this.kind.toType(this.payload) : null;
    }

    /** Whether the payload is a number that moves smoothly (a float or a double). */
    public boolean isReal()
    {
        return this.kind == NbtValueKind.FLOAT || this.kind == NbtValueKind.DOUBLE;
    }

    /** Whether the payload is a whole number (a byte, a short, an int or a long). */
    public boolean isCount()
    {
        return this.kind == NbtValueKind.BYTE || this.kind == NbtValueKind.SHORT || this.kind == NbtValueKind.INT || this.kind == NbtValueKind.LONG;
    }

    /** Whether the other value is of the same kind, both present and numbers: what a line needs. */
    public boolean sameNumberAs(NbtTrackValue other)
    {
        return this.enabled && other.enabled && this.kind == other.kind && (this.isReal() || this.isCount());
    }

    @Override
    public boolean equals(Object other)
    {
        return other instanceof NbtTrackValue value && this.enabled == value.enabled && this.kind == value.kind && Objects.equals(this.payload, value.payload);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.enabled, this.kind, this.payload);
    }
}
