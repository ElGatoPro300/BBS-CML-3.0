package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.entity.ActorReplayAdapter;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorPlaybackState;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public class ActionPlayer
{
    public Film film;
    public int tick;
    public boolean playing = true;
    public int countdown;
    public int exception;
    public PlayerType type;

    public boolean syncing;
    public boolean stopDamage = true;

    private ServerPlayer serverPlayer;
    private ServerLevel world;
    private int duration;

    private Map<String, LivingEntity> actors = new HashMap<>();

    /** Film tick at which each actor died, to bring it back when the playhead goes before it. */
    private final Map<String, Integer> deathTicks = new HashMap<>();

    /**
     * Damage each actor took from anything but the recorded attack and damage clips, by film tick.
     * The clips are accounted for by {@link ActorCombatPreview}, which also covers what a seek skipped.
     */
    private final Map<String, TreeMap<Integer, Float>> damageLog = new HashMap<>();
    private boolean runningClips;

    private List<ItemStack> cachedInventory = new ArrayList<>();
    private Form cachedForm;

    private float cacheHp;
    private int cacheHunger;
    private int cacheXpLevel;
    private float cacheXpProgress;
    private boolean currentTickActionApplied;
    private final Map<String, ActorPlaybackState> eventClocks = new HashMap<>();
    private final Map<String, SuperFakePlayer> proxies = new HashMap<>();
    private final List<MobEffectInstance> cachedEffects = new ArrayList<>();
    private CompoundTag cachedHunger = new CompoundTag();

    public ActionPlayer(ServerPlayer serverPlayer, ServerLevel world, Film film, int tick, int countdown, int exception, PlayerType type)
    {
        this.world = world;
        this.film = film;
        this.tick = tick;
        this.countdown = countdown;
        this.exception = exception;
        this.type = type;

        this.serverPlayer = serverPlayer;
        this.duration = film.camera.calculateDuration();

        this.updateReplayEntities();

        Replay fpReplay = film.getFirstPersonReplay();

        if (this.type == PlayerType.NORMAL && this.serverPlayer != null && fpReplay != null)
        {
            for (int i = 0; i < this.serverPlayer.getInventory().getContainerSize(); i++)
            {
                this.cachedInventory.add(serverPlayer.getInventory().getItem(i).copy());
                this.serverPlayer.getInventory().setItem(i, CollectionUtils.getSafe(this.film.inventory.getStacks(), i, ItemStack.EMPTY));
            }

            Morph morph = Morph.getMorph(this.serverPlayer);

            if (morph != null)
            {
                this.cachedForm = FormUtils.copy(morph.getForm());
            }

            ServerNetwork.sendMorphToTracked(this.serverPlayer, fpReplay.form.get());

            this.cacheHp = this.serverPlayer.getHealth();
            this.cacheHunger = this.serverPlayer.getFoodData().getFoodLevel();
            this.cacheXpLevel = this.serverPlayer.experienceLevel;
            this.cacheXpProgress = this.serverPlayer.experienceProgress;
            TagValueOutput hunger = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            this.serverPlayer.getFoodData().addAdditionalSaveData(hunger);
            this.cachedHunger = hunger.buildResult();

            for (MobEffectInstance effect : this.serverPlayer.getActiveEffects())
            {
                this.cachedEffects.add(new MobEffectInstance(effect));
            }

            applyFilmPlayerSettingsTo(this.serverPlayer, this.film.hp.get(), this.film.hunger.get(), this.film.xpLevel.get(), this.film.xpProgress.get());
        }
    }

    public static void applyFilmPlayerSettingsTo(ServerPlayer player, float hp, float hunger, int xpLevel, float xpProgress)
    {
        player.setHealth(hp);
        player.getFoodData().setFoodLevel((int) hunger);
        player.setExperienceLevels(xpLevel);
        player.experienceProgress = xpProgress;
    }

    public void updateReplayEntities()
    {
        Map<String, LivingEntity> previousActors = new HashMap<>(this.actors);

        this.actors.clear();

        List<Replay> list = this.film.replays.getList();

        for (int i = 0; i < list.size(); i++)
        {
            Replay replay = list.get(i);
            /* The first person option only matters for a normal playback (commands); in the
             * film editor and the recording the replay is a regular one */
            boolean firstPerson = replay.fp.get() && this.type == PlayerType.NORMAL;
            boolean isActor = replay.actor.get() || firstPerson;

            if (i == this.exception || !isActor || !ReplayGroups.isEnabled(replay))
            {
                continue;
            }

            if (firstPerson && this.serverPlayer != null)
            {
                previousActors.remove(replay.getId());
                this.actors.put(replay.getId(), this.serverPlayer);
            }
            else
            {
                LivingEntity previous = previousActors.remove(replay.getId());

                if (previous instanceof ActorEntity actor)
                {
                    this.actors.put(replay.getId(), actor);
                    this.apply(actor, replay, this.tick, false);
                    continue;
                }

                this.deathTicks.remove(replay.getId());
                this.actors.put(replay.getId(), this.spawnActor(replay));
            }
        }

        for (LivingEntity entity : previousActors.values())
        {
            this.releaseActor(entity, false);
        }

        this.broadcastActors();
    }

    private ActorEntity spawnActor(Replay replay)
    {
        ActorEntity actor = new ActorEntity(BBSMod.ACTOR_ENTITY, this.world);

        actor.setForm(FormUtils.copy(replay.form.get()));
        if (actor.getForm() != null)
        {
            actor.getForm().attachFilmVariables(() -> this.film.globalVariables);
        }

        actor.setDamageListener(lost ->
        {
            if (!this.runningClips)
            {
                this.damageLog.computeIfAbsent(replay.getId(), key -> new TreeMap<>()).merge(this.tick, lost, Float::sum);
            }
        });

        this.apply(actor, replay, this.tick, false);
        this.world.addFreshEntity(actor);

        return actor;
    }

    private void broadcastActors()
    {
        for (ServerPlayer player : this.world.players())
        {
            ServerNetwork.sendActors(player, this.film.getId(), this.actors);
        }
    }

    /**
     * Remember when each actor died. A dead actor is gone for the rest of the playback unless
     * the "sync deaths with timeline" setting brings it back (see {@link #reviveActorsBefore}).
     */
    private void recordDeaths()
    {
        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            if (entry.getValue() instanceof ActorEntity actor && (actor.isDeadOrDying() || actor.getRemovalReason() == Entity.RemovalReason.KILLED))
            {
                this.deathTicks.putIfAbsent(entry.getKey(), this.tick);
            }
        }
    }

    /**
     * With "sync deaths with timeline" on, moving the playhead before the moment an actor died
     * brings it back, as a new actor in the state of that tick; moving it to or past the death
     * keeps it dead. With the setting off, a dead actor stays removed until the playback restarts.
     */
    private void reviveActorsBefore(int tick)
    {
        if (BBSSettings.replaySyncDeathTimeline != null && !BBSSettings.replaySyncDeathTimeline.get())
        {
            return;
        }

        boolean changed = false;
        Iterator<Map.Entry<String, Integer>> it = this.deathTicks.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<String, Integer> entry = it.next();

            if (tick >= entry.getValue())
            {
                continue;
            }

            it.remove();

            Replay replay = (Replay) this.film.replays.get(entry.getKey());

            if (replay == null || !ReplayGroups.isEnabled(replay) || !replay.actor.get())
            {
                continue;
            }

            if (this.actors.get(entry.getKey()) instanceof ActorEntity dead && !dead.isRemoved())
            {
                dead.discardKeepingItems();
            }

            this.actors.put(entry.getKey(), this.spawnActor(replay));
            changed = true;
        }

        if (changed)
        {
            this.broadcastActors();
        }
    }

    public ServerLevel getWorld()
    {
        return this.world;
    }

    public boolean ownsInventory(ServerPlayer player)
    {
        return this.serverPlayer == player && this.type == PlayerType.NORMAL && !this.cachedInventory.isEmpty();
    }

    public void apply(LivingEntity actor, Replay replay, float tick, boolean ticking)
    {
        if (actor instanceof ActorEntity entity)
        {
            ActorReplayAdapter.apply(entity, replay, (int) tick, ticking && this.playing);
            return;
        }

        double x = replay.keyframes.x.interpolate(tick);
        double y = replay.keyframes.y.interpolate(tick);
        double z = replay.keyframes.z.interpolate(tick);
        float yawHead = replay.keyframes.headYaw.interpolate(tick).floatValue();
        float yawBody = replay.keyframes.bodyYaw.interpolate(tick).floatValue();
        float pitch = replay.keyframes.pitch.interpolate(tick).floatValue();

        Vec3 pos = actor.position();

        if (ticking)
        {
            actor.move(MoverType.SELF, new Vec3(x - pos.x, y - pos.y, z - pos.z));
        }

        actor.setPos(x, y, z);
        actor.setYRot(yawHead);
        actor.setYHeadRot(yawHead);
        actor.setXRot(pitch);
        actor.setYBodyRot(yawBody);
        actor.setShiftKeyDown(replay.keyframes.sneaking.interpolate(tick) > 0);
        actor.setSprinting(replay.keyframes.sprinting.interpolate(tick) > 0);
        actor.setOnGround(replay.keyframes.grounded.interpolate(tick) > 0);
        SuperFakePlayer proxy = this.proxies.get(replay.getId());
        boolean recordedInventory = actor instanceof ServerPlayer && proxy != null && proxy.getRecordedSession().hasInventory();
        if (!recordedInventory)
        {
            actor.setItemSlot(EquipmentSlot.OFFHAND, replay.keyframes.offHand.interpolate(tick, ItemStack.EMPTY));
            actor.setItemSlot(EquipmentSlot.HEAD, replay.keyframes.armorHead.interpolate(tick, ItemStack.EMPTY));
            actor.setItemSlot(EquipmentSlot.CHEST, replay.keyframes.armorChest.interpolate(tick, ItemStack.EMPTY));
            actor.setItemSlot(EquipmentSlot.LEGS, replay.keyframes.armorLegs.interpolate(tick, ItemStack.EMPTY));
            actor.setItemSlot(EquipmentSlot.FEET, replay.keyframes.armorFeet.interpolate(tick, ItemStack.EMPTY));
        }

        if (actor instanceof ServerPlayer player)
        {
            int selectedSlot = player.getInventory().selected;
            int slot = MathUtils.clamp(replay.keyframes.selectedSlot.interpolate(this.tick), 0, 8);

            if (selectedSlot != slot)
            {
                ServerNetwork.sendSelectedSlot(player, slot);
            }

            if (!recordedInventory)
            {
                actor.setItemSlot(EquipmentSlot.MAINHAND, replay.keyframes.mainHand.interpolate(tick, ItemStack.EMPTY));
            }
        }
        else
        {
            actor.setItemSlot(EquipmentSlot.MAINHAND, replay.keyframes.mainHand.interpolate(tick, ItemStack.EMPTY));
        }

        double vx = x - replay.keyframes.x.interpolate(tick - 1);
        double vy = y - replay.keyframes.y.interpolate(tick - 1);
        double vz = z - replay.keyframes.z.interpolate(tick - 1);

        if (vy == 0D)
        {
            vy = -0.0784D;
        }

        actor.setDeltaMovement(vx, vy, vz);

        actor.fallDistance = replay.keyframes.fall.interpolate(tick);
    }

    public boolean tick()
    {
        if (this.countdown > 0)
        {
            this.countdown -= 1;

            return false;
        }

        this.recordDeaths();

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            Replay replay = (Replay) this.film.replays.get(entry.getKey());

            if (replay != null)
            {
                this.apply(entry.getValue(), replay, this.tick, true);
            }
        }

        for (Map.Entry<String, SuperFakePlayer> entry : this.proxies.entrySet())
        {
            Replay replay = (Replay) this.film.replays.get(entry.getKey());
            if (replay == null || !ReplayGroups.isEnabled(replay))
            {
                entry.getValue().getRecordedSession().clearWorldItems();
            }
        }
        for (int i = 0; i < this.film.replays.getList().size(); i++)
        {
            Replay replay = this.film.replays.getList().get(i);
            if (i != this.exception && ReplayGroups.isEnabled(replay))
            {
                SuperFakePlayer proxy = this.proxies.computeIfAbsent(replay.getId(), key -> SuperFakePlayer.get(this.world, UUID.randomUUID()));
                proxy.getRecordedSession().worldItems(proxy, replay, replay.getTick(this.tick));
                if (!this.playing && replay.faithfulInventory.get())
                {
                    proxy.getRecordedSession().prepareInventory(replay, this.actors.get(replay.getId()), replay.getTick(this.tick));
                    proxy.getRecordedSession().finishInventory(replay, this.actors.get(replay.getId()), replay.getTick(this.tick));
                }
            }
        }
        if (!this.playing)
        {
            return false;
        }

        if (this.tick >= 0)
        {
            this.applyAction(false, this.currentTickActionApplied);
            this.currentTickActionApplied = false;
        }

        this.tick += 1;

        return !this.syncing && this.tick >= this.duration;
    }

    private void applyAction(boolean seeking, boolean skipSeekActions)
    {
        List<Replay> list = this.film.replays.getList();

        for (int i = 0; i < list.size(); i++)
        {
            if (i == this.exception)
            {
                continue;
            }

            Replay replay = list.get(i);

            if (!ReplayGroups.isEnabled(replay))
            {
                continue;
            }

            LivingEntity actor = this.actors.get(replay.getId());

            if (actor instanceof ActorEntity entity)
            {
                if (seeking || !entity.isAlive() || entity.isRemoved() || !entity.getPlaybackState().applyEvents(this.tick))
                {
                    continue;
                }
            }
            else if (replay.actor.get() && actor == null)
            {
                continue;
            }

            if (!seeking && !this.eventClocks.computeIfAbsent(replay.getId(), key -> new ActorPlaybackState()).applyEvents(this.tick))
            {
                continue;
            }

            SuperFakePlayer fakePlayer = this.proxies.computeIfAbsent(replay.getId(), key -> SuperFakePlayer.get(this.world, UUID.randomUUID()));
            this.runningClips = true;
            fakePlayer.setFilmActors(this.actors);

            try
            {
                replay.applyActions(actor, fakePlayer, this.film, this.tick, seeking, skipSeekActions && !(actor instanceof ActorEntity));
            }
            finally
            {
                this.runningClips = false;
            }
        }
    }

    public void syncData(DataPath key, BaseType data)
    {
        BaseValue baseValue;

        try
        {
            baseValue = this.film.getRecursively(key);
        }
        catch (IllegalStateException missing)
        {
            /* A channel the client has just created (the first keyframe of a modifier track) does not exist in this copy of the
             * film yet; it arrives whole with the next save, so there is nothing to apply and nothing to report */
            return;
        }

        if (baseValue != null)
        {
            baseValue.fromData(data);
            this.proxies.values().forEach(proxy -> proxy.getRecordedSession().invalidate());

            if (baseValue.getId().equals("actor") || baseValue.getId().equals("enabled") || baseValue.getId().equals("replays"))
            {
                this.updateReplayEntities();
            }
        }
    }

    public void goTo(int tick)
    {
        this.goTo(this.tick, tick);
    }

    public void goTo(int from, int tick)
    {
        if (tick < from)
        {
            this.forgetEventsFrom(tick);
        }

        this.reviveActorsBefore(tick);

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            Replay replay = (Replay) this.film.replays.get(entry.getKey());

            if (replay != null)
            {
                this.apply(entry.getValue(), replay, tick, false);
            }
        }

        if (from != tick)
        {
            this.tick = from;

            while (this.tick != tick)
            {
                this.tick += this.tick > tick ? -1 : 1;

                this.applyAction(true, false);
            }

            this.currentTickActionApplied = this.tick >= 0;
        }

        this.syncCombatState(tick, from);
    }

    /**
     * After rewinding, the frames from the new position on are not executed any more in the
     * eyes of the session, so playing forward again repeats their actions (a shot arrow is
     * shot again). Pausing or stepping on a frame still does not repeat it.
     */
    /**
     * Gives every living actor the health it has at {@code tick}: its maximum minus what the recorded
     * attack and damage clips did before that tick (worked out by {@link ActorCombatPreview}, so a
     * restart or a forward scrub does not forget the earlier hits) and minus the other damage it took
     * before that tick. An actor that the clips had already killed by then is removed, and the death
     * tick is kept so that moving the playhead before it brings the actor back.
     */
    private void syncCombatState(int tick, int from)
    {
        Map<String, Float> health = new HashMap<>();

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            if (entry.getValue() instanceof ActorEntity actor)
            {
                health.put(entry.getKey(), actor.getMaxHealth());
            }
        }

        if (health.isEmpty())
        {
            return;
        }

        Map<String, ActorCombatPreview.Result> preview = ActorCombatPreview.compute(this.film, this.exception, tick, health);
        boolean changed = false;

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            if (!(entry.getValue() instanceof ActorEntity actor))
            {
                continue;
            }

            String id = entry.getKey();
            ActorCombatPreview.Result result = preview.get(id);
            TreeMap<Integer, Float> log = this.damageLog.get(id);

            if (log != null && tick < from)
            {
                log.tailMap(tick, true).clear();
            }

            if (result != null && result.lethalTick() >= 0)
            {
                this.deathTicks.putIfAbsent(id, result.lethalTick() + 1);

                if (!actor.isRemoved())
                {
                    actor.discardKeepingItems();
                    changed = true;
                }

                continue;
            }

            if (actor.isRemoved() || actor.isDeadOrDying())
            {
                continue;
            }

            float lost = result == null ? 0F : result.damage();

            if (log != null)
            {
                for (float other : log.headMap(tick).values())
                {
                    lost += other;
                }
            }

            actor.setHealth(Math.max(0.01F, actor.getMaxHealth() - lost));
            actor.hurtTime = 0;
            actor.deathTime = 0;
            actor.setInvulnerableTime(0);
        }

        if (changed)
        {
            this.broadcastActors();
        }
    }

    private void forgetEventsFrom(int tick)
    {
        this.eventClocks.values().forEach(clock -> clock.forgetFrom(tick));

        for (LivingEntity entity : this.actors.values())
        {
            if (entity instanceof ActorEntity actor)
            {
                actor.getPlaybackState().forgetFrom(tick);
            }
        }
    }

    public void stop()
    {
        for (SuperFakePlayer proxy : this.proxies.values())
        {
            proxy.getRecordedSession().clear();
            proxy.closeReplayChest();
            if (proxy.fishing != null)
            {
                proxy.fishing.discard();
                proxy.fishing = null;
            }
        }

        this.proxies.clear();
        for (LivingEntity value : this.actors.values())
        {
            this.releaseActor(value, true);

            /* The player bound to a first person replay keeps whatever state the last
             * sample left on it, which would go on running after the film is stopped */
            if (value == this.serverPlayer)
            {
                this.releasePlayerState(this.serverPlayer);
            }
        }

        if (this.type == PlayerType.NORMAL && this.serverPlayer != null && this.film.getFirstPersonReplay() != null)
        {
            for (int i = 0; i < this.serverPlayer.getInventory().getContainerSize(); i++)
            {
                this.serverPlayer.getInventory().setItem(i, this.cachedInventory.get(i));
            }

            ServerNetwork.sendMorphToTracked(this.serverPlayer, this.cachedForm);

            this.serverPlayer.setHealth(this.cacheHp);
            this.serverPlayer.getFoodData().setFoodLevel(this.cacheHunger);
            this.serverPlayer.experienceProgress = this.cacheXpProgress;
            this.serverPlayer.setExperienceLevels(this.cacheXpLevel);
            this.serverPlayer.getFoodData().readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, this.serverPlayer.level().registryAccess(), this.cachedHunger));
            this.serverPlayer.removeAllEffects();

            for (MobEffectInstance effect : this.cachedEffects)
            {
                this.serverPlayer.addEffect(new MobEffectInstance(effect));
            }
        }
    }

    private void releasePlayerState(ServerPlayer player)
    {
        player.stopUsingItem();
        player.releaseUsingItem();
        player.setSprinting(false);
        player.setShiftKeyDown(false);
        player.fallDistance = 0F;
    }

    public void returnCollectedItems()
    {
        for (LivingEntity entity : this.actors.values())
        {
            if (entity instanceof ActorEntity actor)
            {
                actor.getActorInventory().drop(actor, false);
            }
        }
    }

    /**
     * @param returnItems whether the collected items go back to the world. Turning the
     *                    Actor option off just removes the entity and keeps the world as it is.
     */
    private void releaseActor(LivingEntity entity, boolean returnItems)
    {
        if (!entity.isAlwaysTicking())
        {
            if (entity instanceof ActorEntity actor)
            {
                actor.setReplayInteractions(false);

                if (returnItems)
                {
                    actor.getActorInventory().drop(actor, false);
                }
                else
                {
                    actor.discardKeepingItems();

                    return;
                }
            }

            entity.discard();
        }
    }

    public void toggle()
    {
        this.playing = !this.playing;
    }
}
