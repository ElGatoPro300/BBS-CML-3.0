package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.LevelTickAccess;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * StructureWorld
 *
 * Mock Level backing block entity renderers (chests, signs, skulls, etc.) of a structure form,
 * redirecting state queries to StructureRenderData so neighboring connections resolve accurately.
 */
public class StructureWorld extends Level
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean reportedFailure;

    private final ClientLevel delegate;
    private final StructureRenderData data;
    private final Map<BlockPos, BlockEntity> blockEntities;

    private StructureWorld(ClientLevel delegate, StructureRenderData data, Map<BlockPos, BlockEntity> blockEntities)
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
        this.data = data;
        this.blockEntities = blockEntities;
    }

    @Nullable
    public static Level create(StructureRenderData data, Map<BlockPos, BlockEntity> blockEntities)
    {
        ClientLevel world = Minecraft.getInstance().level;

        if (world == null)
        {
            return null;
        }

        try
        {
            return new StructureWorld(world, data, blockEntities);
        }
        catch (Exception e)
        {
            if (!reportedFailure)
            {
                reportedFailure = true;
                LOGGER.warn("Could not instantiate StructureWorld, falling back to real client world.", e);
            }

            return null;
        }
    }

    @Override
    public BlockState getBlockState(BlockPos pos)
    {
        return this.data.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos)
    {
        return this.data.getBlockState(pos).getFluidState();
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos)
    {
        return this.blockEntities.get(pos);
    }

    @Override
    public ChunkSource getChunkSource()
    {
        return this.delegate.getChunkSource();
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks()
    {
        return this.delegate.getBlockTicks();
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks()
    {
        return this.delegate.getFluidTicks();
    }

    @Override
    public TickRateManager tickRateManager()
    {
        return this.delegate.tickRateManager();
    }

    @Override
    public RecipeAccess recipeAccess()
    {
        return this.delegate.recipeAccess();
    }

    @Override
    public Scoreboard getScoreboard()
    {
        return this.delegate.getScoreboard();
    }

    @Override
    public FeatureFlagSet enabledFeatures()
    {
        return this.delegate.enabledFeatures();
    }

    public float getShade(Direction direction, boolean shaded)
    {
        return StructureLighting.getBrightness(direction, shaded);
    }

    @Override
    public int getBrightness(LightLayer type, BlockPos pos)
    {
        return this.data.getLighting().getLightLevel(type, pos);
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int biomeX, int biomeY, int biomeZ)
    {
        return this.delegate.getUncachedNoiseBiome(biomeX, biomeY, biomeZ);
    }

    @Override
    public int getSeaLevel()
    {
        return this.delegate.getSeaLevel();
    }

    @Override
    public List<? extends Player> players()
    {
        return List.of();
    }

    @Override
    protected LevelEntityGetter<Entity> getEntities()
    {
        return null;
    }

    @Nullable
    @Override
    public Entity getEntity(int id)
    {
        return null;
    }

    @Override
    public Collection<EnderDragonPart> dragonParts()
    {
        return this.delegate.dragonParts();
    }

    @Nullable
    @Override
    public MapItemSavedData getMapData(MapId id)
    {
        return null;
    }

    @Override
    public PotionBrewing potionBrewing()
    {
        return this.delegate.potionBrewing();
    }

    @Override
    public FuelValues fuelValues()
    {
        return this.delegate.fuelValues();
    }

    @Override
    public EnvironmentAttributeSystem environmentAttributes()
    {
        return this.delegate.environmentAttributes();
    }

    @Override
    public void setRespawnData(LevelData.RespawnData spawnPoint)
    {
        this.delegate.setRespawnData(spawnPoint);
    }

    @Override
    public LevelData.RespawnData getRespawnData()
    {
        return this.delegate.getRespawnData();
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags)
    {}

    @Override
    public void destroyBlockProgress(int entityId, BlockPos pos, int progress)
    {}

    @Override
    public void playSeededSound(@Nullable Entity source, double x, double y, double z, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed)
    {}

    @Override
    public void playSeededSound(@Nullable Entity source, Entity entity, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed)
    {}

    @Override
    public void levelEvent(@Nullable Entity source, int eventId, BlockPos pos, int data)
    {}

    @Override
    public void gameEvent(Holder<GameEvent> event, Vec3 emitterPos, GameEvent.Context emitter)
    {}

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
        WeightedList<ExplosionParticleInfo> blockParticles,
        Holder<SoundEvent> soundEvent)
    {}

    @Override
    public WorldBorder getWorldBorder()
    {
        return this.delegate.getWorldBorder();
    }

    @Override
    public ClockManager clockManager()
    {
        return this.delegate.clockManager();
    }

    @Override
    public String gatherChunkSourceStats()
    {
        return "StructureWorld";
    }
}
