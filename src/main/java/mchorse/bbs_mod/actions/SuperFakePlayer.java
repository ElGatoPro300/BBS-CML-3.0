package mchorse.bbs_mod.actions;

import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.command.permission.PermissionPredicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.scoreboard.Team;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stat;
import net.minecraft.util.math.BlockPos;

import com.mojang.authlib.GameProfile;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;

public class SuperFakePlayer extends ServerPlayerEntity
{
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("12345678-9ABC-DEF1-2345-6789ABCDEF69"), "[BBS Player]");
    private static final Map<SuperFakePlayer.FakePlayerKey, SuperFakePlayer> FAKE_PLAYER_MAP = new MapMaker().weakValues().makeMap();

    private LivingEntity replayActor;
    private Map<String, LivingEntity> filmActors = Map.of();
    private final RecordedActionSession recordedSession = new RecordedActionSession();
    /** The chest that an interaction of the replay opened, which stays open until a clip or the end of the film closes it. */
    private BlockPos replayChest;

    public RecordedActionSession getRecordedSession()
    {
        return this.recordedSession;
    }

    public static SuperFakePlayer get(ServerWorld world)
    {
        Objects.requireNonNull(world, "World may not be null.");

        return FAKE_PLAYER_MAP.computeIfAbsent(new SuperFakePlayer.FakePlayerKey(world, PROFILE), key -> new SuperFakePlayer(key.world, key.profile));
    }

    public static SuperFakePlayer get(ServerWorld world, UUID replayIdentity)
    {
        GameProfile profile = new GameProfile(replayIdentity, "[BBS Replay]");
        return FAKE_PLAYER_MAP.computeIfAbsent(new FakePlayerKey(world, profile), key -> new SuperFakePlayer(key.world, key.profile));
    }

    protected SuperFakePlayer(ServerWorld world, GameProfile profile)
    {
        super(world.getServer(), world, profile, SyncedClientOptions.createDefault());

        this.networkHandler = new SuperFakePlayerNetworkHandler(this);
    }

    /** The entities that the film plays, by the id of their replay (the live map of the action player). */
    public Map<String, LivingEntity> getFilmActors()
    {
        return this.filmActors;
    }

    public void setFilmActors(Map<String, LivingEntity> actors)
    {
        this.filmActors = actors;
    }

    public LivingEntity getReplayActor()
    {
        return this.replayActor;
    }

    public void setReplayActor(LivingEntity actor)
    {
        this.replayActor = actor;
    }

    @Override
    public PermissionPredicate getPermissions()
    {
        return PermissionPredicate.ALL;
    }

    @Override
    public ServerCommandSource getCommandSource()
    {
        /* Replay commands must not broadcast feedback to connected operators. */
        return super.getCommandSource().withSilent();
    }

    @Override
    public void tick()
    {}

    @Override
    public void setClientOptions(SyncedClientOptions settings)
    {}

    @Override
    public void increaseStat(Stat<?> stat, int amount)
    {}

    @Override
    public void resetStat(Stat<?> stat)
    {}

    @Override
    public boolean isInvulnerableTo(ServerWorld world, DamageSource damageSource)
    {
        return true;
    }

    @Nullable
    @Override
    public Team getScoreboardTeam()
    {
        return null;
    }

    @Override
    public void sleep(BlockPos pos)
    {}

    @Override
    public boolean startRiding(Entity entity, boolean force, boolean shouldCancelInteract)
    {
        return this.replayActor != null && this.replayActor.startRiding(entity, force, true);
    }

    /** Opens the chest with its lid and its sound, since the fake player has no screen that would do it. */
    public void openReplayChest(BlockPos pos)
    {
        this.closeReplayChest();

        BlockState state = this.getEntityWorld().getBlockState(pos);

        if (state.getBlock() instanceof ChestBlock)
        {
            this.getEntityWorld().addSyncedBlockEvent(pos, state.getBlock(), 1, 1);
            this.getEntityWorld().playSound(null, pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.5F, this.getEntityWorld().getRandom().nextFloat() * 0.1F + 0.9F);
            this.replayChest = pos.toImmutable();
        }
    }

    public void closeReplayChest()
    {
        if (this.replayChest == null)
        {
            return;
        }

        BlockPos pos = this.replayChest;
        BlockState state = this.getEntityWorld().getBlockState(pos);

        this.replayChest = null;

        if (state.getBlock() instanceof ChestBlock)
        {
            this.getEntityWorld().addSyncedBlockEvent(pos, state.getBlock(), 1, 0);
            this.getEntityWorld().playSound(null, pos, SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.5F, this.getEntityWorld().getRandom().nextFloat() * 0.1F + 0.9F);
        }
    }

    @Override
    public void openEditSignScreen(SignBlockEntity sign, boolean front)
    {}

    @Override
    public OptionalInt openHandledScreen(@Nullable NamedScreenHandlerFactory factory)
    {
        return OptionalInt.empty();
    }

    @Override
    public void openHorseInventory(AbstractHorseEntity horse, Inventory inventory)
    {}

    private record FakePlayerKey(ServerWorld world, GameProfile profile)
    {}
}
