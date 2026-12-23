package mchorse.bbs_mod.film.capture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * What the menus of the capture of entities were left with, for as long as the game runs: the same for every film. The entities are
 * forgotten in another world, as they are not there.
 */
public final class EntityCaptureMemory
{
    /** The choices: the conditions are the saved ones, the entities are kept also while they are out of the area. */
    public final MobCaptureSetup setup = new MobCaptureSetup();
    /** The types whose entities are shown in the list. */
    public final Set<String> openedTypes = new HashSet<>();
    /** The entities that already got their starting mark of the vanilla mob playback. */
    public final Set<UUID> vanillaSeen = new HashSet<>();
    /** Whether the record menu captures entities. */
    public boolean capturing;
    /** Whether the conditions are shown and not the entities. */
    public boolean conditions;

    private WeakReference<ClientPlayNetworkHandler> world = new WeakReference<>(null);

    public EntityCaptureMemory()
    {
        this.setup.loadFromPreferences();
    }

    /** Forgets the entities when the player joined another world since the last time. */
    public void refresh()
    {
        ClientPlayNetworkHandler current = MinecraftClient.getInstance().getNetworkHandler();

        if (this.world.get() != current)
        {
            this.world = new WeakReference<>(current);
            this.setup.selectedEntities.clear();
            this.setup.vanillaPlaybackEntities.clear();
            this.vanillaSeen.clear();
        }
    }
}
