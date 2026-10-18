package mchorse.bbs_mod.actions;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.stats.Stat;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.scores.PlayerTeam;

import com.mojang.authlib.GameProfile;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;

public class SuperFakePlayer extends ServerPlayer
{
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("12345678-9ABC-DEF1-2345-6789ABCDEF69"), "[BBS Player]");
    private static final Map<SuperFakePlayer.FakePlayerKey, SuperFakePlayer> FAKE_PLAYER_MAP = new MapMaker().weakValues().makeMap();

    private LivingEntity replayActor;
    private final RecordedActionSession recordedSession = new RecordedActionSession();

    public RecordedActionSession getRecordedSession()
    {
        return this.recordedSession;
    }

    public static SuperFakePlayer get(ServerLevel world)
    {
        Objects.requireNonNull(world, "World may not be null.");

        return FAKE_PLAYER_MAP.computeIfAbsent(new SuperFakePlayer.FakePlayerKey(world, PROFILE), key -> new SuperFakePlayer(key.world, key.profile));
    }

    public static SuperFakePlayer get(ServerLevel world, UUID replayIdentity)
    {
        GameProfile profile = new GameProfile(replayIdentity, "[BBS Replay]");
        return FAKE_PLAYER_MAP.computeIfAbsent(new FakePlayerKey(world, profile), key -> new SuperFakePlayer(key.world, key.profile));
    }

    protected SuperFakePlayer(ServerLevel world, GameProfile profile)
    {
        super(world.getServer(), world, profile, ClientInformation.createDefault());

        this.connection = new SuperFakePlayerNetworkHandler(this);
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
    public PermissionSet permissions()
    {
        return PermissionSet.ALL_PERMISSIONS;
    }

    @Override
    public CommandSourceStack createCommandSourceStack()
    {
        /* Replay commands must not broadcast feedback to connected operators. */
        return super.createCommandSourceStack().withSuppressedOutput();
    }

    @Override
    public void tick()
    {}

    @Override
    public void updateOptions(ClientInformation settings)
    {}

    @Override
    public void awardStat(Stat<?> stat, int amount)
    {}

    @Override
    public void resetStat(Stat<?> stat)
    {}

    @Override
    public boolean isInvulnerableTo(ServerLevel world, DamageSource damageSource)
    {
        return true;
    }

    @Nullable
    @Override
    public PlayerTeam getTeam()
    {
        return null;
    }

    @Override
    public boolean startSleeping(BlockPos pos)
    {
        return false;
    }

    @Override
    public boolean startRiding(Entity entity, boolean force, boolean shouldCancelInteract)
    {
        return this.replayActor != null && this.replayActor.startRiding(entity, force, true);
    }

    @Override
    public void openTextEdit(SignBlockEntity sign, SignTextSlot textSlot)
    {}

    @Override
    public OptionalInt openMenu(@Nullable MenuProvider factory)
    {
        return OptionalInt.empty();
    }

    @Override
    public void openHorseInventory(AbstractHorse horse, Container inventory)
    {}

    private record FakePlayerKey(ServerLevel world, GameProfile profile)
    {}
}
