package mchorse.bbs_mod.modifiers.effects;

/**
 * What is read at a time, for the modifiers that change it ({@link ITimeModifier}): a modifier may cover the pose and leave the movement alone.
 * Made by the factories; each kind uses only the fields its factory asks for.
 *
 * @param path  the stable path of a property, the id of a channel or the id of a clip; {@code null} when it is not known
 * @param part  the component of a property ({@code null}: the whole of it) or the track of a clip
 * @param limbs the chain of body parts of the form, as the limbs of the Limb scope are written ({@code ""}: the form that is asked for), or
 *              {@code null} when it is not known or does not matter: the Limb scope then reaches nothing
 * @param bone  the bone, or {@code null} for the whole form
 */
public record TimeTarget(Kind kind, String path, String part, String limbs, String bone)
{
    public enum Kind
    {
        /** The keys of a modifier of the Form or Limb scope. */
        MODIFIER,
        /** A property of the form that is not a transform nor a pose. */
        PROPERTY,
        /** A transform track of the form. */
        TRANSFORM,
        /** A keyed pose, or a bone of it. */
        POSE,
        /** The animation that is not keyed: the idle, the swing of the limbs, the simulation of a particle effect. */
        PROCEDURAL,
        /** The physics of a chain of bones. */
        PHYSICS,
        /** The frame of the animated textures. */
        TEXTURES,
        /** A numeric channel of the entity ({@code x}, {@code bodyYaw}...). */
        CHANNEL,
        /** A numeric track of a camera clip. */
        CLIP,
        /** Whatever of the form: covered by a modifier that covers something. */
        ANY
    }

    public static final TimeTarget MODIFIER = new TimeTarget(Kind.MODIFIER, null, null, "", null);
    public static final TimeTarget TEXTURES = new TimeTarget(Kind.TEXTURES, null, null, null, null);
    public static final TimeTarget ANY = new TimeTarget(Kind.ANY, null, null, null, null);

    /** The properties, the transforms and the procedural animation of the form as a whole. */
    public static final TimeTarget PROPERTIES = property(null, null, "");
    public static final TimeTarget TRANSFORMS = transform(null, null, "");
    public static final TimeTarget PROCEDURAL = procedural("", null);

    public static TimeTarget property(String path, String component, String limbs)
    {
        return new TimeTarget(Kind.PROPERTY, path, component, limbs, null);
    }

    public static TimeTarget transform(String path, String component, String limbs)
    {
        return new TimeTarget(Kind.TRANSFORM, path, component, limbs, null);
    }

    public static TimeTarget pose(String path, String limbs, String bone)
    {
        return new TimeTarget(Kind.POSE, path, null, limbs, bone);
    }

    public static TimeTarget procedural(String limbs, String bone)
    {
        return new TimeTarget(Kind.PROCEDURAL, null, null, limbs, bone);
    }

    /** @param bone the first bone of the chain */
    public static TimeTarget physics(String limbs, String bone)
    {
        return new TimeTarget(Kind.PHYSICS, null, null, limbs, bone);
    }

    public static TimeTarget channel(String id)
    {
        return new TimeTarget(Kind.CHANNEL, id, null, null, null);
    }

    public static TimeTarget clip(String clip, String track)
    {
        return new TimeTarget(Kind.CLIP, clip, track, null, null);
    }

    /** The same, seen from a form above: what belongs to a body part is found through the chain that leads to it. */
    public TimeTarget from(String prefix)
    {
        return prefix.isEmpty() || this.limbs == null ? this : new TimeTarget(this.kind, this.path, this.part, prefix + this.limbs, this.bone);
    }
}
