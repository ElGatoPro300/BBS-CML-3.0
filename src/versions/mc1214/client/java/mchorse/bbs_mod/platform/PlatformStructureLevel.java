package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;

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

    @Override
    public PotionBrewing potionBrewing()
    {
        return this.delegate.potionBrewing();
    }

    @Nullable
    @Override
    public MapItemSavedData getMapData(MapId id)
    {
        return null;
    }

    @Override
    public void setMapData(MapId id, MapItemSavedData state)
    {}

    @Override
    public MapId getFreeMapId()
    {
        return new MapId(0);
    }

    @Override
    public void gameEvent(Holder<GameEvent> event, Vec3 position, GameEvent.Context context)
    {}

    @Override
    public RecipeAccess recipeAccess()
    {
        return this.delegate.recipeAccess();
    }

    @Override
    public int getSeaLevel()
    {
        return this.delegate.getSeaLevel();
    }

    @Override
    public Collection<EnderDragonPart> dragonParts()
    {
        return this.delegate.dragonParts();
    }

    @Override
    public FuelValues fuelValues()
    {
        return this.delegate.fuelValues();
    }

    @Override
    public void explode(
        @Nullable Entity entity,
        @Nullable DamageSource damageSource,
        @Nullable ExplosionDamageCalculator behavior,
        double x,
        double y,
        double z,
        float power,
        boolean createFire,
        Level.ExplosionInteraction explosionSourceType,
        ParticleOptions smallParticle,
        ParticleOptions largeParticle,
        Holder<SoundEvent> soundEvent)
    {}

    @Override
    public String gatherChunkSourceStats()
    {
        return "StructureWorld";
    }
}
