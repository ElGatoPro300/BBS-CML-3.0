package mchorse.bbs_mod.film.capture;

import net.minecraft.entity.Entity;

/**
 * Where the particle being made comes from, for the routes the capture has to tell apart. For now one: the swirls of a potion, which an
 * entity makes in its own tick on the client. Set for the length of that tick by a mixin; read on the client thread only.
 */
public final class ParticleOrigin
{
    private static Entity swirls;

    private ParticleOrigin()
    {}

    public static void enterSwirls(Entity entity)
    {
        swirls = entity;
    }

    public static void exitSwirls()
    {
        swirls = null;
    }

    /** @return the entity whose potion swirls are being made, {@code null} for any other particle */
    public static Entity swirlsOf()
    {
        return swirls;
    }
}
