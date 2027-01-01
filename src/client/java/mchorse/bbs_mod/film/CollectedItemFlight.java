package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;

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
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void fly(Minecraft client, int itemId, double x, double y, double z)
    {
        ClientLevel world = client.level;
        Entity item = world == null ? null : world.getEntity(itemId);

        if (!(item instanceof ItemEntity))
        {
            return;
        }

        /* Never added to the world: the particle of the game only asks an entity where it is */
        ArmorStand place = new ArmorStand(world, x, y, z);
        RandomSource random = world.getRandom();

        world.playLocalSound(item.getX(), item.getY(), item.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, VOLUME,
            (random.nextFloat() - random.nextFloat()) * PITCH_SPREAD + PITCH, false);
        EntityRenderer itemRenderer = client.getEntityRenderDispatcher().getRenderer(item);
        EntityRenderState itemState = itemRenderer.createRenderState(item, 1F);

        try (FilmParticleScope scope = FilmParticleScope.open())
        {
            client.particleEngine.add(new ItemPickupParticle(world, itemState, place, place.position()));
        }
    }
}
