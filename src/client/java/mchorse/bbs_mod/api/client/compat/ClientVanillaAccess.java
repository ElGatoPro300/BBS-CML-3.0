package mchorse.bbs_mod.api.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Optional;

/** Client-only access and scheduling. Never reference this class from a common entrypoint. */
public class ClientVanillaAccess
{
    public static Minecraft client()
    {
        return Minecraft.getInstance();
    }

    public static Optional<LocalPlayer> player()
    {
        return Optional.ofNullable(client().player);
    }

    public static Optional<ClientLevel> world()
    {
        return Optional.ofNullable(client().level);
    }

    public static Optional<Entity> cameraEntity()
    {
        return Optional.ofNullable(client().getCameraEntity());
    }

    public static void execute(Runnable task)
    {
        client().execute(task);
    }
}
