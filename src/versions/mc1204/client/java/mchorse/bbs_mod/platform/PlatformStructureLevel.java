package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/** A world that stands for the one of the client, without maps nor events of its own. */
public abstract class PlatformStructureLevel extends Level
{
    protected final ClientLevel delegate;

    protected PlatformStructureLevel(ClientLevel delegate)
    {
        super(
            (WritableLevelData) delegate.getLevelData(),
            delegate.dimension(),
            delegate.registryAccess(),
            delegate.dimensionTypeRegistration(),
            delegate.getProfilerSupplier(),
            true,
            false,
            0L,
            0
        );

        this.delegate = delegate;
    }

    @Override
    public TickRateManager tickRateManager()
    {
        return this.delegate.tickRateManager();
    }

    @Nullable
    @Override
    public MapItemSavedData getMapData(String id)
    {
        return null;
    }

    @Override
    public void setMapData(String id, MapItemSavedData state)
    {}

    @Override
    public int getFreeMapId()
    {
        return 0;
    }

    @Override
    public void gameEvent(GameEvent event, Vec3 position, GameEvent.Context context)
    {}

    @Override
    public RecipeManager getRecipeManager()
    {
        return this.delegate.getRecipeManager();
    }
}
