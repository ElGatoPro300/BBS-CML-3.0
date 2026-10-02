package mchorse.bbs_mod.forms.structure;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.FuelRegistry;
import net.minecraft.item.map.MapState;
import net.minecraft.particle.BlockParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.recipe.RecipeManager;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.featuretoggle.FeatureSet;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.collection.WeightedPool;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.MutableWorldProperties;
import net.minecraft.world.World;
import net.minecraft.world.WorldProperties;
import net.minecraft.world.attribute.WorldEnvironmentAttributeAccess;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.ChunkManager;
import net.minecraft.world.entity.EntityLookup;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.explosion.ExplosionBehavior;
import net.minecraft.world.tick.QueryableTickScheduler;
import net.minecraft.world.tick.TickManager;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * StructureWorld
 *
 * Mock World backing block entity renderers (chests, signs, skulls, etc.) of a structure form,
 * redirecting state queries to StructureRenderData so neighboring connections resolve accurately.
 */
public class StructureWorld extends World
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean reportedFailure;

    private final ClientWorld delegate;
    private final StructureRenderData data;
    private final Map<BlockPos, BlockEntity> blockEntities;

    private StructureWorld(ClientWorld delegate, StructureRenderData data, Map<BlockPos, BlockEntity> blockEntities)
    {
        super(
            (MutableWorldProperties) delegate.getLevelProperties(),
            delegate.getRegistryKey(),
            delegate.getRegistryManager(),
            delegate.getDimensionEntry(),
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
    public static World create(StructureRenderData data, Map<BlockPos, BlockEntity> blockEntities)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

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
    public ChunkManager getChunkManager()
    {
        return this.delegate.getChunkManager();
    }

    @Override
    public QueryableTickScheduler<Block> getBlockTickScheduler()
    {
        return this.delegate.getBlockTickScheduler();
    }

    @Override
    public QueryableTickScheduler<Fluid> getFluidTickScheduler()
    {
        return this.delegate.getFluidTickScheduler();
    }

    @Override
    public TickManager getTickManager()
    {
        return this.delegate.getTickManager();
    }

    @Override
    public RecipeManager getRecipeManager()
    {
        return this.delegate.getRecipeManager();
    }

    @Override
    public Scoreboard getScoreboard()
    {
        return this.delegate.getScoreboard();
    }

    @Override
    public FeatureSet getEnabledFeatures()
    {
        return this.delegate.getEnabledFeatures();
    }

    @Override
    public float getBrightness(Direction direction, boolean shaded)
    {
        return StructureLighting.getBrightness(direction, shaded);
    }

    @Override
    public int getLightLevel(LightType type, BlockPos pos)
    {
        return this.data.getLighting().getLightLevel(type, pos);
    }

    @Override
    public RegistryEntry<Biome> getGeneratorStoredBiome(int biomeX, int biomeY, int biomeZ)
    {
        return this.delegate.getGeneratorStoredBiome(biomeX, biomeY, biomeZ);
    }

    @Override
    public int getSeaLevel()
    {
        return this.delegate.getSeaLevel();
    }

    @Override
    public List<? extends PlayerEntity> getPlayers()
    {
        return List.of();
    }

    @Override
    protected EntityLookup<Entity> getEntityLookup()
    {
        return null;
    }

    @Nullable
    @Override
    public Entity getEntityById(int id)
    {
        return null;
    }

    @Override
    public Collection<EnderDragonPart> getEnderDragonParts()
    {
        return this.delegate.getEnderDragonParts();
    }

    @Nullable
    @Override
    public MapState getMapState(MapIdComponent id)
    {
        return null;
    }

    @Override
    public BrewingRecipeRegistry getBrewingRecipeRegistry()
    {
        return this.delegate.getBrewingRecipeRegistry();
    }

    @Override
    public FuelRegistry getFuelRegistry()
    {
        return this.delegate.getFuelRegistry();
    }

    @Override
    public WorldEnvironmentAttributeAccess getEnvironmentAttributes()
    {
        return this.delegate.getEnvironmentAttributes();
    }

    @Override
    public void setSpawnPoint(WorldProperties.SpawnPoint spawnPoint)
    {
        this.delegate.setSpawnPoint(spawnPoint);
    }

    @Override
    public WorldProperties.SpawnPoint getSpawnPoint()
    {
        return this.delegate.getSpawnPoint();
    }

    @Override
    public void updateListeners(BlockPos pos, BlockState oldState, BlockState newState, int flags)
    {}

    @Override
    public void setBlockBreakingInfo(int entityId, BlockPos pos, int progress)
    {}

    @Override
    public void playSound(@Nullable Entity source, double x, double y, double z, RegistryEntry<SoundEvent> sound, SoundCategory category, float volume, float pitch, long seed)
    {}

    @Override
    public void playSoundFromEntity(@Nullable Entity source, Entity entity, RegistryEntry<SoundEvent> sound, SoundCategory category, float volume, float pitch, long seed)
    {}

    @Override
    public void syncWorldEvent(@Nullable Entity source, int eventId, BlockPos pos, int data)
    {}

    @Override
    public void emitGameEvent(RegistryEntry<GameEvent> event, Vec3d emitterPos, GameEvent.Emitter emitter)
    {}

    @Override
    public void createExplosion(
        @Nullable Entity entity,
        @Nullable DamageSource damageSource,
        @Nullable ExplosionBehavior behavior,
        double x,
        double y,
        double z,
        float power,
        boolean createFire,
        World.ExplosionSourceType explosionSourceType,
        ParticleEffect smallParticle,
        ParticleEffect largeParticle,
        WeightedPool<BlockParticleEffect> blockParticles,
        RegistryEntry<SoundEvent> soundEvent)
    {}

    @Override
    public WorldBorder getWorldBorder()
    {
        return this.delegate.getWorldBorder();
    }

    @Override
    public String asString()
    {
        return "StructureWorld";
    }
}
