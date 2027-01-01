package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.random.Random;

/**
 * The flight of an item that a replay of a film picks up. The one who takes it on the server is a
 * player that no client knows, and the game flies the items of an unknown collector into whoever
 * watches: here it goes to the place the replay was at, with the sound of the game.
 */
public final class CollectedItemFlight
{
    private static final float VOLUME = 0.2F;
    private static final float PITCH = 2F;
    private static final float PITCH_SPREAD = 1.4F;

    private CollectedItemFlight()
    {}

    /** @param itemId the entity that is picked up; the point is the feet of who takes it */
    public static void fly(MinecraftClient client, int itemId, double x, double y, double z)
    {
        ClientWorld world = client.world;
        Entity item = world == null ? null : world.getEntityById(itemId);

        if (!(item instanceof ItemEntity))
        {
            return;
        }

        /* Never added to the world: the particle of the game only asks an entity where it is */
        ArmorStandEntity place = new ArmorStandEntity(world, x, y, z);
        Random random = world.getRandom();

        world.playSoundClient(item.getX(), item.getY(), item.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, VOLUME,
            (random.nextFloat() - random.nextFloat()) * PITCH_SPREAD + PITCH, false);
        @SuppressWarnings("rawtypes")
        EntityRenderer itemRenderer = client.getEntityRenderDispatcher().getRenderer(item);
        EntityRenderState itemState = itemRenderer.getAndUpdateRenderState(item, 1F);

        try (FilmParticleScope scope = FilmParticleScope.open())
        {
            client.particleManager.addParticle(new ItemPickupParticle(world, itemState, place, place.getEntityPos()));
        }
    }
}
