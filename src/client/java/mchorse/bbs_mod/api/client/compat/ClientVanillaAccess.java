package mchorse.bbs_mod.api.client.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

import java.util.Optional;

/** Client-only access and scheduling. Never reference this class from a common entrypoint. */
public class ClientVanillaAccess
{
    public static MinecraftClient client()
    {
        return MinecraftClient.getInstance();
    }

    public static Optional<ClientPlayerEntity> player()
    {
        return Optional.ofNullable(client().player);
    }

    public static Optional<ClientWorld> world()
    {
        return Optional.ofNullable(client().world);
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
