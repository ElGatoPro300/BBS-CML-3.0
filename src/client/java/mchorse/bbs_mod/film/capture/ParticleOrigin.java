package mchorse.bbs_mod.film.capture;

import net.minecraft.entity.Entity;

/**
 * Where the particle being made comes from, for the routes the capture has to tell apart: the swirls of a potion, which an entity makes
 * in its own tick on the client, and what an entity makes when the server sends it a status (hearts, the cloud of a villager). Each is
 * set for the length of that call by a mixin; read on the client thread only.
 */
public final class ParticleOrigin
{
    private static Entity swirls;
    private static Entity status;
    private static int statusCode;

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

    public static void enterStatus(Entity entity, int code)
    {
        status = entity;
        statusCode = code;
    }

    public static void exitStatus()
    {
        status = null;
    }

    /** @return the entity the server sent a status to while its particles are being made, {@code null} for any other particle */
    public static Entity statusOf()
    {
        return status;
    }

    public static int statusCode()
    {
        return statusCode;
    }

    /** @return the entity whose potion swirls are being made, {@code null} for any other particle */
    public static Entity swirlsOf()
    {
        return swirls;
    }
}
