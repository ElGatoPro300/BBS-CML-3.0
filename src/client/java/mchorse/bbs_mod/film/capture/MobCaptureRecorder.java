package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobSizes;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Turns the mobs around a take into replays while a film is being recorded, and records them
 * every tick. The world side of the capture: it reads the game and writes the film, and leaves
 * every decision to the pure classes next to it ({@link CaptureSessions}, {@link DeathTimeline}).
 *
 * <p>A mob that dies is recorded for the 20 ticks of its death, then hidden with the puff of
 * smoke ({@link MobDeathCapture}); one that vanishes without dying is only hidden.</p>
 */
public final class MobCaptureRecorder
{
    static final List<String> MOB_GROUPS = List.of(ReplayKeyframes.GROUP_POSITION, ReplayKeyframes.GROUP_ROTATION, ReplayKeyframes.GROUP_ACTIONS);

    private final CaptureSessions sessions = new CaptureSessions();
    private final MobNbtCapture nbtTracks = new MobNbtCapture();
    private final RailVehicleCapture rails = new RailVehicleCapture();
    private final RollingSoundCapture rolling = new RollingSoundCapture();
    /** The clips of the rolling sound that may still be sounding, for each cart, which are cut when it stops. */
    private final Map<Integer, List<SoundActionClip>> rollingClips = new HashMap<>();
    /** The NBT keys that do not become tracks in this take; {@code null} until the overlay says, which leaves the saved choice. */
    private Set<String> excludedNbtKeys;
    private final ConversionTracker conversions = new ConversionTracker();
    /** The mobs the server said are turning into another one: their removal is not a plain vanish. */
    private final Set<Integer> converting = new HashSet<>();
    /** The group of each entity type opened by this take (type id to the id of the group). */
    private final Map<String, String> typeGroups = new HashMap<>();
    private int lastTick;
    /** What to do with players, set by the overlay at the start of a take. */
    private boolean capturePlayers = true;
    private boolean playerNametags;
    private boolean playerModelForms;
    /** Whether the take records the sounds of the captured entities (set by the overlay, off by default). */
    private boolean recordSounds;
    /** Whether the take records the leads; {@code null} until the overlay says, which leaves the saved choice. */
    private Boolean recordRopes;
    private final LeashCapture leashes = new LeashCapture();
    private final FishingCapture fishing = new FishingCapture();
    private final OrbCapture orbs = new OrbCapture();
    private Boolean recordOrbs;
    private final ParticleEffectsCapture particleEffects = new ParticleEffectsCapture();
    private final EntityParticleCapture entityParticles = new EntityParticleCapture();
    private final EmitterCapture emitters = new EmitterCapture();
    private final PacketParticleCapture packets = new PacketParticleCapture();
    /** The replay of the recording player, as the last tick said. */
    private int playerReplayIndex = -1;
    /** Whether the take records the particle effects of its entities; {@code null} until the overlay says, which leaves the saved choice. */
    private Boolean recordParticleEffects;
    /** Whether the take records the particles of the packets of the server; {@code null} until the overlay says, which leaves the saved choice. */
    private Boolean recordWorldParticles;
    /** Whether the particle packet being read is of a fish of the take. */
    private boolean takingParticle;
    /** Whether the particle packet being read is one the take records as an emitter of a Particle group. */
    private boolean takingPacket;
    /** Whether the links to the recording player were cleared from where this take starts. */
    private boolean playerMountCleared;
    /** Every replay this take captured, also the ones whose mob is gone, to thin them when the take ends. */
    private final Set<Replay> capturedReplays = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The replays of the take that just ended, kept after {@link #finish} for the server to receive them (see {@link #takeFinishedReplays}). */
    private List<Replay> finishedReplays = new ArrayList<>();
    private final MobSoundDetector soundDetector = new MobSoundDetector();
    private final SoundDedup soundDedup = new SoundDedup();
    private final RecordedSoundTracker soundTracker = new RecordedSoundTracker();

    /** Whether the capture of mobs is on and a take of a film is running. */
    public static boolean isEnabled()
    {
        return BBSSettings.recordingAutoCaptureMobs.get();
    }

    /**
     * Opens the group for an entity type in this take: the replays captured from then on of that
     * type go into it. Returns the id of the group (the existing one when the type has it).
     */
    public String openTypeGroup(Film film, String typeId, String label)
    {
        String existing = this.typeGroups.get(typeId);

        if (existing != null && this.groupExists(film, existing))
        {
            return existing;
        }

        String[] uid = {""};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay group = replays.addReplay();

            group.isGroup.set(true);
            group.label.set(label);
            uid[0] = group.ensureUid();
        });

        this.typeGroups.put(typeId, uid[0]);

        return uid[0];
    }

    private boolean groupExists(Film film, String uid)
    {
        for (Replay replay : film.replays.getList())
        {
            if (replay.isGroup.get() && uid.equals(replay.uid.get()))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether the entity can have the vanilla mob playback: a living mob, but not a player that is captured as a model form. */
    public static boolean allowsVanillaPlayback(Entity entity, boolean playerModelForms)
    {
        return entity instanceof LivingEntity && !(entity instanceof PlayerEntity && playerModelForms);
    }

    /** The replay of a captured entity, or -1. */
    public int replayIndexFor(int entityId)
    {
        return this.sessions.replayIndexFor(entityId);
    }

    /** Whether the sounds of the captured entities are recorded in this take. */
    boolean recordsSounds()
    {
        return this.recordSounds;
    }

    /** Makes a replay of the entity at the tick and starts following it; false when it cannot be captured. */
    public boolean tryCapture(Film film, int tick, Entity target)
    {
        return this.capture(film, tick, target, true, null, BBSSettings.recordingVanillaMobPlaybackDefault.get());
    }

    /**
     * The server said that a mob became another one. When the old one is captured, the successor
     * is captured as soon as it shows up, in the group the old replay had; a mob that was already
     * hidden in silence is matched with the announcement through the removals the tracker keeps.
     */
    public void onConversion(Film film, int oldEntityId, int newEntityId)
    {
        CaptureSession session = this.sessions.find(oldEntityId);

        if (session != null)
        {
            this.converting.add(oldEntityId);
            this.conversions.expectSuccessor(newEntityId, this.inheritOf(film, session));

            return;
        }

        ConversionTracker.Inherit inherit = this.conversions.takeRemoval(oldEntityId);

        if (inherit != null)
        {
            this.conversions.expectSuccessor(newEntityId, inherit);
        }
    }

    private ConversionTracker.Inherit inheritOf(Film film, CaptureSession session)
    {
        List<Replay> replays = film.replays.getList();
        Replay replay = session.replayIndex >= 0 && session.replayIndex < replays.size() ? replays.get(session.replayIndex) : null;

        return new ConversionTracker.Inherit(replay == null ? "" : replay.group.get(), replay != null && replay.vanillaMobPlayback.get());
    }

    private boolean capture(Film film, int tick, Entity target, boolean refresh, ConversionTracker.Inherit inherit, boolean vanilla)
    {
        if (film == null || tick < 0 || !this.canCapture(target))
        {
            return false;
        }

        Form form = target instanceof PlayerEntity player ? PlayerCaptureForms.create(player, this.playerModelForms) : EntityFormCapture.capture(target);

        if (form == null)
        {
            return false;
        }

        int[] index = {-1};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();

            /* A captured mob takes the hitbox and the shadow it had in the world */
            if (form instanceof MobForm mobForm)
            {
                MobSizes.fitHitbox(mobForm, target);
                mobForm.hitbox.set(true);
                replay.shadowSize.set(MobSizes.shadowRadius(target));
                replay.shadowSizeZ.set(MobSizes.shadowRadius(target));
            }

            replay.form.set(form);
            replay.label.set(label(target));

            if (form instanceof MobForm)
            {
                replay.excludedNbtKeys.set(new HashSet<>(this.takeExcludedKeys()));
            }

            if (target instanceof PlayerEntity player && this.playerNametags)
            {
                replay.nameTag.set(player.getGameProfile().getName());
            }

            String type = Registries.ENTITY_TYPE.getId(target.getType()).toString();
            String group = this.typeGroups.get(type);

            /* A successor stays in the group of the mob it replaces; the others join the group their type has in this take */
            if (inherit != null && !inherit.group().isEmpty() && this.groupExists(film, inherit.group()))
            {
                replay.group.set(inherit.group());
            }
            else if (group != null && this.groupExists(film, group))
            {
                replay.group.set(group);
            }
            else
            {
                replay.category.set(type);
            }

            /* A successor keeps the playback of the mob it replaces; the others take the default of the settings */
            replay.vanillaMobPlayback.set((inherit != null ? inherit.vanillaPlayback() : vanilla) && allowsVanillaPlayback(target, this.playerModelForms));
            this.record(replay, target, tick);

            if (inherit != null)
            {
                MobDeathCapture.appear(replay, tick);
            }

            index[0] = replays.getList().indexOf(replay);
        });

        if (index[0] < 0)
        {
            return false;
        }

        boolean player = target instanceof PlayerEntity;
        CaptureSession session = new CaptureSession(target.getId(), index[0], target instanceof LivingEntity, target.getUuid(), player, player && this.playerNametags, player && this.playerModelForms);

        MobDeathCapture.samplePose(session.last, target);
        session.tracksSnowTrail = target.getType() == EntityType.SNOW_GOLEM;

        if (target instanceof LivingEntity living)
        {
            MobDeathCapture.recordFire(film.replays.getList().get(index[0]), session, living, tick);
        }

        this.sessions.add(session);
        this.capturedReplays.add(film.replays.getList().get(index[0]));

        if (refresh)
        {
            refreshFilmUi(film);
        }

        return true;
    }

    /**
     * Captures what the overlay picked at the start of a take: one group per entity type, with a
     * replay for each picked entity of that type inside it.
     */
    public void bulkCapture(Film film, int tick, MobCaptureSetup setup)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (film == null || setup == null || player == null)
        {
            return;
        }

        /* The options belong to the whole take, also when nothing is picked and mobs are captured by hitting them */
        this.capturePlayers = setup.capturePlayers;
        this.playerNametags = setup.playerNametags;
        this.playerModelForms = setup.playerModelForms;
        this.recordSounds = setup.recordSounds;
        this.excludedNbtKeys = new HashSet<>(setup.excludedNbtKeys);
        this.recordRopes = setup.recordRopes;
        this.recordOrbs = setup.recordOrbs;
        this.recordParticleEffects = setup.recordParticleEffects;
        this.recordWorldParticles = setup.recordWorldParticles;
        this.packets.begin(setup.worldParticleTypes, setup.area(player.getX(), player.getY(), player.getZ()));

        if (this.recordSounds)
        {
            this.soundDetector.start();
        }

        if (!setup.shouldCapture())
        {
            return;
        }

        CaptureConditions area = setup.area(player.getX(), player.getY(), player.getZ());
        boolean any = false;

        for (MobCaptureAreaScanner.TypeBucket bucket : MobCaptureAreaScanner.scan(area, setup.capturePlayers).values())
        {
            List<Entity> picked = new ArrayList<>();

            for (Entity entity : bucket.entities)
            {
                if (setup.selectedEntityIds.contains(entity.getId()) && this.canCapture(entity))
                {
                    picked.add(entity);
                }
            }

            if (picked.isEmpty())
            {
                continue;
            }

            this.openTypeGroup(film, bucket.typeId, bucket.label);

            for (Entity entity : picked)
            {
                any |= this.capture(film, tick, entity, false, null, setup.vanillaPlaybackEntityIds.contains(entity.getId()));
            }
        }

        if (any)
        {
            refreshFilmUi(film);
        }
    }

    /** Records every captured entity for the tick. */
    public void recordTick(Film film, int tick)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (film == null || world == null || tick < 0)
        {
            return;
        }

        /* Orbs are recorded also when mobs are not */
        if (this.recordsOrbs())
        {
            this.orbs.record(this, film, tick);
        }

        this.collectSounds(film, tick, world);

        if (this.sessions.isEmpty() && this.conversions.isEmpty())
        {
            return;
        }

        this.lastTick = tick;

        Iterator<CaptureSession> iterator = this.sessions.list().iterator();
        boolean changed = false;

        while (iterator.hasNext())
        {
            CaptureSession session = iterator.next();

            if (session.replayIndex < 0 || session.replayIndex >= film.replays.getList().size())
            {
                iterator.remove();
                this.sessions.forget(session.entityId);

                continue;
            }

            Replay replay = film.replays.getList().get(session.replayIndex);

            if (session.timeline.isWaitingForRespawn())
            {
                changed |= this.tryRespawn(replay, session, tick, world);

                continue;
            }

            Entity entity = world.getEntityById(session.entityId);
            DeathTimeline.Step step = session.timeline.step(observe(entity));

            switch (step.action())
            {
                case RECORD ->
                {
                    MobDeathCapture.samplePose(session.last, entity);
                    this.record(replay, entity, tick);

                    if (!session.playerEntity)
                    {
                        this.nbtTracks.record(replay, session, entity, tick, replay.excludedNbtKeys.get());
                    }

                    if (entity instanceof LivingEntity living)
                    {
                        MobDeathCapture.recordFire(replay, session, living, tick);

                        if (session.tracksSnowTrail)
                        {
                            SnowTrailCapture.record(replay, session, living, tick, world);
                        }
                    }

                    this.recordMount(film, session, entity, tick);
                }
                case DEATH_FRAME ->
                {
                    if (step.beginsDeath())
                    {
                        MobDeathCapture.begin(replay, session, entity, tick, world);

                        changed = true;
                    }

                    MobDeathCapture.frame(replay, session, entity, tick, step.deathTime());

                    if (step.finishesDeath())
                    {
                        MobDeathCapture.disappear(replay, tick, !session.playerEntity);
                        session.timeline.finishDeath();
                        this.sessions.forget(session.entityId);

                        /* A player comes back: its session waits for the respawn */
                        if (!session.playerEntity)
                        {
                            iterator.remove();
                        }

                        changed = true;
                    }
                }
                case REMOVE_HIDDEN, SILENT_REMOVAL, PLAYER_GONE ->
                {
                    if (step.action() == DeathTimeline.Action.SILENT_REMOVAL)
                    {
                        this.followRemoval(film, session);
                    }

                    MobDeathCapture.disappear(replay, tick, false);
                    this.sessions.forget(session.entityId);

                    if (step.action() != DeathTimeline.Action.PLAYER_GONE)
                    {
                        iterator.remove();
                    }

                    changed = true;
                }
                case NONE ->
                {}
            }
        }

        if (this.captureSuccessors(film, tick, world))
        {
            changed = true;
        }

        if (changed)
        {
            refreshFilmUi(film);
        }
    }

    /** Gives each sound heard in the last tick to the captured entity that made it, once, with the tick it was recorded at. */
    private void collectSounds(Film film, int tick, ClientWorld world)
    {
        if (!this.recordSounds)
        {
            return;
        }

        /* The loop of a minecart is not heard as a sound that starts: it is made again from its speed */
        for (CaptureSession session : this.sessions.view())
        {
            Entity entity = this.sessions.isCaptured(session.entityId) ? world.getEntityById(session.entityId) : null;

            if (entity != null)
            {
                this.rolling.note(entity, tick, (sound) -> this.addSoundClip(film, sound, BBSSettings.recordingSoundRealDuration.get() ? this.rolling.length() : 1, BBSSettings.recordingSoundRealDuration.get()), (id, at) -> this.cutRolling(film, id, at), (id, samples) -> this.setRollingVolume(film, id, samples));
            }
        }

        this.applyStopped(film, tick);

        List<MobSoundDetector.Heard> heard = this.soundDetector.drain();

        if (heard.isEmpty())
        {
            return;
        }

        /* The sounds of players are the ones of the PLAYERS category; the player that records is never a candidate, so its own are never a mob's */
        List<SoundOwners.Candidate> mobs = new ArrayList<>();
        List<SoundOwners.Candidate> players = new ArrayList<>();

        for (CaptureSession session : this.sessions.view())
        {
            Entity entity = this.sessions.isCaptured(session.entityId) ? world.getEntityById(session.entityId) : null;

            if (entity != null)
            {
                (session.playerEntity ? players : mobs).add(new SoundOwners.Candidate(entity.getId(), entity.getX(), entity.getY(), entity.getZ()));
            }
        }

        for (MobSoundDetector.Heard sound : heard)
        {
            if (this.recordsRopes() && this.fishing.playsSound(sound.soundId(), sound.x(), sound.y(), sound.z())
                || this.recordsOrbs() && this.orbs.playsSound(sound.soundId()))
            {
                continue;
            }

            boolean playerSound = sound.category().equals("PLAYERS");
            int owner = this.sessions.isCaptured(sound.followedEntityId()) ? sound.followedEntityId() : SoundOwners.nearest(sound.x(), sound.y(), sound.z(), playerSound ? players : mobs, null);

            /* The rolling of a cart is made again from its speed (above): the same sound heard here would be a second clip over it */
            if (owner >= 0 && sound.soundId().equals(SoundEvents.ENTITY_MINECART_RIDING.getId().toString()) && world.getEntityById(owner) instanceof AbstractMinecartEntity)
            {
                continue;
            }

            if (owner >= 0 && this.soundDedup.accept(tick, owner, sound.soundId()))
            {
                this.recordHeard(film, tick, owner, sound);
            }
        }
    }

    /** A captured entity that rides something sits, and the replay of what it rides says it carries it. */
    private void recordMount(Film film, CaptureSession session, Entity entity, int tick)
    {
        Entity vehicle = entity.getVehicle();
        List<Replay> replays = film.replays.getList();

        Replay rider = replays.get(session.replayIndex);

        MountCapture.writeRiding(rider, vehicle != null, tick);

        if (vehicle != null)
        {
            /* What a captured entity rides is part of the scene too (a mob in a boat): it is captured with it */
            if (this.sessions.replayIndexFor(vehicle.getId()) < 0)
            {
                this.capture(film, tick, vehicle, true, null, false);
            }

            MountCapture.writeMount(rider, this.sessions.replayIndexFor(vehicle.getId()), tick);
        }
        else
        {
            MountCapture.writeMount(rider, -1, tick);
        }
    }

    /**
     * The player who records rides a captured mount: the replay of the player gets the link to it. The
     * vehicle of the player is captured too, so the mount shows in the film. The links to the player
     * that an earlier take left on the mounts (the old way) are cleared from this tick on first.
     *
     * @param playerReplayIndex the replay the player is recorded in
     */
    public void recordPlayerMount(Film film, int tick, int playerReplayIndex)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        List<Replay> replays = film.replays.getList();

        if (player == null || tick < 0 || playerReplayIndex < 0 || playerReplayIndex >= replays.size())
        {
            return;
        }

        if (!this.playerMountCleared)
        {
            this.playerMountCleared = true;

            for (Replay replay : replays)
            {
                MountTracks.removeLinksFrom(replay, tick, playerReplayIndex);
            }
        }

        Entity vehicle = player.getVehicle();

        if (vehicle == null || !isEnabled())
        {
            MountCapture.writeMount(replays.get(playerReplayIndex), -1, tick);

            return;
        }

        if (this.sessions.replayIndexFor(vehicle.getId()) < 0)
        {
            this.capture(film, tick, vehicle, true, null, false);
        }

        MountCapture.writeMount(replays.get(playerReplayIndex), this.sessions.replayIndexFor(vehicle.getId()), tick);
    }

    /**
     * Records the ropes at the tick: who holds the leads ({@link LeashCapture}) and the casts of the players
     * ({@link FishingCapture}), which are recorded also when mobs are not.
     *
     * @param playerReplayIndex the replay the player is recorded in
     */
    public void recordRopes(Film film, int tick, int playerReplayIndex)
    {
        if (!this.recordsRopes())
        {
            return;
        }

        if (isEnabled())
        {
            this.leashes.record(this, film, tick, playerReplayIndex);
        }

        this.fishing.record(this, film, tick, playerReplayIndex);
    }

    /** Records the potion swirls of the captured entities and of the recording player. */
    public void recordParticleEffects(Film film, int tick, int playerReplayIndex)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;

        if (!this.recordsParticleEffects() || world == null || self == null)
        {
            return;
        }

        this.playerReplayIndex = playerReplayIndex;
        this.entityParticles.flush();
        this.emitters.begin(tick);
        this.emitters.flush(tick);

        Map<LivingEntity, Integer> targets = new LinkedHashMap<>();

        targets.put(self, playerReplayIndex);

        for (CaptureSession session : this.sessions.list())
        {
            if (session.livingEntity && world.getEntityById(session.entityId) instanceof LivingEntity living && living != self)
            {
                targets.put(living, session.replayIndex);
            }
        }

        this.particleEffects.record(film, tick, targets);
    }

    /** Whether the take records the particle effects of its entities, as {@link #recordsRopes}. */
    public boolean recordsParticleEffects()
    {
        if (CoopSessionClient.isCoopTakeActive())
        {
            return false;
        }

        return this.recordParticleEffects != null ? this.recordParticleEffects : BBSSettings.recordingMobCaptureConditions.recordParticleEffects.get();
    }

    /**
     * Notes a particle the server made an entity make with a status. {@code true} when the take records it (the entity is the recording
     * player or a captured one, and the option is on), so the particles of the point of view do not repeat it.
     */
    boolean takesStatusParticle(Entity entity, int status, ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz, int tick, Film film)
    {
        if (!this.recordsParticleEffects() || film == null)
        {
            return false;
        }

        int index = entity == MinecraftClient.getInstance().player ? this.playerReplayIndex : this.sessions.replayIndexFor(entity.getId());

        return this.entityParticles.note(entity, status, CollectionUtils.getSafe(film.replays.getList(), index), effect, x, y, z, vx, vy, vz, tick);
    }

    /** Notes an emitter of the game started on an entity of the take, to live {@code age} ticks. */
    void noteEmitter(Entity entity, ParticleEffect effect, int age, int tick, Film film)
    {
        if (!this.recordsParticleEffects() || film == null)
        {
            return;
        }

        int index = entity == MinecraftClient.getInstance().player ? this.playerReplayIndex : this.sessions.replayIndexFor(entity.getId());
        Replay replay = CollectionUtils.getSafe(film.replays.getList(), index);

        if (replay != null)
        {
            this.emitters.begin(tick);
            this.emitters.note(entity, effect, age, replay, tick);
        }
    }

    /** Whether the particles of this entity that the game makes itself (swirls, emitters) are recorded by the take, so nothing else records them. */
    boolean takesSwirlsOf(Entity entity)
    {
        return this.recordsParticleEffects() && (entity == MinecraftClient.getInstance().player || this.sessions.isCaptured(entity.getId()));
    }

    /**
     * Whether the take records its ropes: what the overlay chose, else the saved choice. A take of a co-op room only
     * sends the tracks of the player, so nothing is made of its casts and leads.
     */
    public boolean recordsRopes()
    {
        if (CoopSessionClient.isCoopTakeActive())
        {
            return false;
        }

        return this.recordRopes != null ? this.recordRopes : BBSSettings.recordingMobCaptureConditions.recordRopes.get();
    }

    /** The excluded keys of the take: what the overlay chose, else the saved choice. */
    private Set<String> takeExcludedKeys()
    {
        return this.excludedNbtKeys != null ? this.excludedNbtKeys : BBSSettings.recordingMobCaptureConditions.excludedNbtKeys.get();
    }

    /** Whether the take records its experience orbs, as {@link #recordsRopes}. */
    public boolean recordsOrbs()
    {
        if (CoopSessionClient.isCoopTakeActive())
        {
            return false;
        }

        return this.recordOrbs != null ? this.recordOrbs : BBSSettings.recordingMobCaptureConditions.recordOrbs.get();
    }

    /** Whether the take records the particles of the packets of the server, as {@link #recordsRopes}. */
    public boolean recordsWorldParticles()
    {
        if (CoopSessionClient.isCoopTakeActive())
        {
            return false;
        }

        return this.recordWorldParticles != null ? this.recordWorldParticles : BBSSettings.recordingMobCaptureConditions.recordWorldParticles.get();
    }

    /** A particle packet arrived: it can be of the fish of a bobber of the take, and if not it can be one the take keeps as an emitter. */
    void readParticles(ParticleS2CPacket packet, int tick)
    {
        this.takingParticle = this.recordsRopes() && this.fishing.particles(packet);
        this.takingPacket = !this.takingParticle && this.recordsWorldParticles() && this.packets.note(packet, tick);
    }

    void doneParticles()
    {
        this.takingParticle = false;
        this.takingPacket = false;
    }

    /** Whether what the packet being read gives off is kept by the take as an emitter, so nothing else records it. */
    boolean takesPacket()
    {
        return this.takingPacket;
    }

    /** Whether what the packet being read gives off is shown by a rope of the take. */
    boolean takesParticle()
    {
        return this.takingParticle;
    }

    /**
     * A heard sound becomes a clip: as long as its sound with the setting of real durations on, one tick with it off. Either way it is followed
     * until it stops, to give the clip the time it lasted when the sound is cut short.
     */
    private void recordHeard(Film film, int tick, int owner, MobSoundDetector.Heard heard)
    {
        boolean real = BBSSettings.recordingSoundRealDuration.get();
        int expected = (int) Math.round(SoundFileLength.ticks(heard.instance().getSound()) / Math.max(0.01D, heard.pitch()));
        RecordedSound sound = new RecordedSound(owner, tick, heard.soundId(), heard.category(), heard.x(), heard.y(), heard.z(), heard.volume(), heard.pitch(), heard.seed());
        boolean fits = real && expected > 1;
        SoundActionClip clip = this.addSoundClip(film, sound, fits ? expected : 1, fits);

        if (clip != null)
        {
            this.soundTracker.add(owner, clip, heard.instance(), tick, expected, heard.volume());
        }
    }

    /** The sounds that stopped before their file ends get the time they lasted, with the sound fitted to it, whatever the setting says. */
    private void applyStopped(Film film, int tick)
    {
        this.applySounds(film, this.soundTracker.poll(tick));
    }

    /** The sounds and the carts that are still sounding when the take ends get the volume they had. */
    private void flushSounds(Film film)
    {
        this.applySounds(film, this.soundTracker.finish());
        this.rolling.flush((id, samples) -> this.setRollingVolume(film, id, samples));
    }

    private void applySounds(Film film, List<RecordedSoundTracker.Stopped> sounds)
    {
        for (RecordedSoundTracker.Stopped stopped : sounds)
        {
            int index = this.sessions.replayIndexFor(stopped.entityId());

            if (index < 0 || index >= film.replays.getList().size())
            {
                continue;
            }

            BaseValue.edit(film.replays.getList().get(index).actions, (actions) ->
            {
                SoundActionClip clip = stopped.clip();

                if (stopped.cut())
                {
                    clip.duration.set(stopped.duration());
                    clip.fit.set(true);
                    clip.layer.set(0);
                    clip.layer.set(actions.findFreeLayer(clip));
                }

                this.fitVolume(clip, stopped.volumes());
            });
        }
    }

    /** The volume of the clip is the loudest the sound was; a sound whose volume changed gets keyframes of the factor of it. */
    private void fitVolume(SoundActionClip clip, float[] samples)
    {
        VolumeKeys.Curve curve = VolumeKeys.fit(samples, clip.duration.get() + 1);

        if (curve == null)
        {
            return;
        }

        clip.volume.set(curve.base());

        if (curve.animated())
        {
            clip.volumeTrack.removeAll();

            for (int i = 0; i < curve.ticks().length; i++)
            {
                clip.volumeTrack.insert(curve.ticks()[i], (double) curve.factors()[i]);
            }

            clip.animateVolume.set(true);
        }
    }

    /** The sound becomes a clip on the replay of its entity, with the seed that keeps its variant. */
    private SoundActionClip addSoundClip(Film film, RecordedSound sound, int duration, boolean fit)
    {
        int index = this.sessions.replayIndexFor(sound.entityId());

        if (index < 0 || index >= film.replays.getList().size())
        {
            return null;
        }

        SoundActionClip[] made = new SoundActionClip[1];

        BaseValue.edit(film.replays.getList().get(index).actions, (actions) ->
        {
            SoundActionClip clip = new SoundActionClip();

            if (sound.follow())
            {
                this.rollingClips.computeIfAbsent(sound.entityId(), (key) -> new ArrayList<>()).add(clip);
            }

            clip.tick.set(sound.tick());
            clip.duration.set(duration);
            clip.fit.set(fit);
            clip.sound.set(sound.soundId());
            clip.category.set(sound.category());
            clip.position.set(new Point(sound.x(), sound.y(), sound.z()));
            clip.volume.set(sound.volume());
            clip.pitch.set(sound.pitch());
            clip.seed.set(sound.seed());
            clip.follow.set(sound.follow());
            clip.layer.set(actions.findFreeLayer(clip));
            actions.addClip(clip);
            made[0] = clip;
        });

        return made[0];
    }

    /** The last rolling clip of a cart takes the volume the loop had over the time the clip covers. */
    private void setRollingVolume(Film film, int entityId, float[] samples)
    {
        List<SoundActionClip> clips = this.rollingClips.get(entityId);
        int index = this.sessions.replayIndexFor(entityId);

        if (clips == null || clips.isEmpty() || samples.length == 0 || index < 0 || index >= film.replays.getList().size())
        {
            return;
        }

        SoundActionClip clip = clips.get(clips.size() - 1);

        BaseValue.edit(film.replays.getList().get(index).actions, (actions) -> this.fitVolume(clip, samples));
    }

    /**
     * The loop of a cart went quiet at a tick: the clips of its rolling that would still be sounding are cut there, as the loop of the game
     * stops with the cart, so the sound does not run on to the end of its file.
     */
    private void cutRolling(Film film, int entityId, int tick)
    {
        List<SoundActionClip> clips = this.rollingClips.remove(entityId);
        int index = this.sessions.replayIndexFor(entityId);

        if (clips == null || index < 0 || index >= film.replays.getList().size())
        {
            return;
        }

        int length = this.rolling.length();

        BaseValue.edit(film.replays.getList().get(index).actions, (actions) ->
        {
            for (SoundActionClip clip : clips)
            {
                if (clip.tick.get() + length > tick)
                {
                    clip.duration.set(Math.max(2, tick - clip.tick.get()));
                    clip.fit.set(true);
                }
            }

            /* A cut clip lasts longer now: each goes to the first row where it overlaps none, in the order they started */
            for (SoundActionClip clip : clips)
            {
                clip.layer.set(0);
                clip.layer.set(actions.findFreeLayer(clip));
            }
        });
    }

    /** A mob vanished in silence: if the server announced a conversion the successor is already awaited, else look around for it. */
    private void followRemoval(Film film, CaptureSession session)
    {
        if (this.converting.remove(session.entityId))
        {
            return;
        }

        ConversionTracker.Inherit inherit = this.inheritOf(film, session);

        this.conversions.rememberRemoval(session.entityId, inherit);
        this.conversions.searchAround(session.last.x, session.last.y, session.last.z, inherit);
    }

    /** Captures the successors that showed up in this tick; true when a replay was made. */
    private boolean captureSuccessors(Film film, int tick, ClientWorld world)
    {
        boolean[] captured = {false};

        this.conversions.tick(new ConversionTracker.Resolver()
        {
            @Override
            public boolean exists(int entityId)
            {
                return world.getEntityById(entityId) != null;
            }

            @Override
            public int findNear(double x, double y, double z)
            {
                return findSuccessorNear(world, MobCaptureRecorder.this.sessions, x, y, z);
            }
        }, (entityId, inherit) ->
        {
            Entity entity = world.getEntityById(entityId);

            if (entity != null && this.canCapture(entity) && this.capture(film, tick, entity, false, inherit, false))
            {
                captured[0] = true;
            }
        });

        return captured[0];
    }

    /** The id of the freshest mob around the point that is not captured yet, or -1. */
    private static int findSuccessorNear(ClientWorld world, CaptureSessions sessions, double x, double y, double z)
    {
        double radius = ConversionTracker.SCAN_RADIUS;
        Box box = new Box(x - radius, y - radius, z - radius, x + radius, y + 2D, z + radius);
        int found = -1;
        double best = Double.MAX_VALUE;

        for (Entity entity : world.getEntitiesByClass(MobEntity.class, box, (candidate) -> true))
        {
            double distance = entity.squaredDistanceTo(x, y, z);

            if (!sessions.isCaptured(entity.getId()) && ConversionTracker.isFreshSuccessor(entity.age) && distance < best)
            {
                best = distance;
                found = entity.getId();
            }
        }

        return found;
    }

    /** Ends the take: a mob that is still dying is finished, the keyframes are thinned and the sessions forgotten. */
    public void finish(Film film)
    {
        if (film != null)
        {
            this.fishing.finish();
            this.particleEffects.finish();
            this.entityParticles.finish();
            this.emitters.finish();
            this.finishPackets(film);
            this.flushSounds(film);

            for (CaptureSession session : this.sessions.list())
            {
                if (session.replayIndex >= 0 && session.replayIndex < film.replays.getList().size() && session.timeline.phase() == DeathTimeline.Phase.DYING)
                {
                    this.finishOpenDeath(film.replays.getList().get(session.replayIndex), session);
                }
            }

            for (Replay replay : this.capturedReplays)
            {
                for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
                {
                    channel.simplify();
                }

                for (BaseValue value : replay.properties.getAll())
                {
                    if (value instanceof KeyframeChannel<?> channel)
                    {
                        channel.simplify();
                    }
                }
            }
        }

        this.finishedReplays = new ArrayList<>(this.capturedReplays);
        this.clear();
    }

    /** The packets of the server that the take kept become a replay with a Particle group, which goes with the others the take made. */
    private void finishPackets(Film film)
    {
        List<Replay> replays = this.packets.finish(film);

        if (!replays.isEmpty())
        {
            this.capturedReplays.addAll(replays);
            refreshFilmUi(film);
        }
    }

    /** The replays that the take captured, once: what the server gets next to the replay of the player, as it has them only as they were captured. */
    public List<Replay> takeFinishedReplays()
    {
        List<Replay> replays = this.finishedReplays;

        this.finishedReplays = new ArrayList<>();

        return replays;
    }

    /** The take stopped in the middle of a death: the frames that are left are written after the last tick. */
    private void finishOpenDeath(Replay replay, CaptureSession session)
    {
        int tick = this.lastTick;
        int deathTime = session.timeline.deathIndex();

        while (deathTime < DeathTimeline.DEATH_TICKS)
        {
            deathTime += 1;
            tick += 1;

            MobDeathCapture.frame(replay, session, null, tick, deathTime);
        }

        MobDeathCapture.disappear(replay, tick, true);
    }

    public void clear()
    {
        this.sessions.clear();
        this.nbtTracks.clear();
        this.rails.clear();
        this.rolling.clear();
        this.rollingClips.clear();
        this.excludedNbtKeys = null;
        this.capturedReplays.clear();
        this.conversions.clear();
        this.converting.clear();
        this.typeGroups.clear();
        this.capturePlayers = true;
        this.playerNametags = false;
        this.playerModelForms = false;
        this.recordSounds = false;
        this.recordRopes = null;
        this.recordOrbs = null;
        this.recordParticleEffects = null;
        this.recordWorldParticles = null;
        this.packets.clear();
        this.particleEffects.clear();
        this.entityParticles.clear();
        this.emitters.clear();
        this.playerReplayIndex = -1;
        this.leashes.clear();
        this.fishing.clear();
        this.orbs.clear();
        this.takingParticle = false;
        this.takingPacket = false;
        this.playerMountCleared = false;
        this.soundDetector.stop();
        this.soundDedup.clear();
        this.soundTracker.clear();
    }

    private boolean canCapture(Entity target)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return target != null
            && target != client.player
            && !(target instanceof ActorEntity)
            && (!(target instanceof PlayerEntity) || (this.capturePlayers && !this.isPlayerCaptured(target.getUuid())))
            && !this.sessions.isCaptured(target.getId());
    }

    /** A player that is dead keeps its session, so it is captured even while its entity is gone. */
    private boolean isPlayerCaptured(UUID uuid)
    {
        for (CaptureSession session : this.sessions.view())
        {
            if (session.playerEntity && uuid.equals(session.entityUuid))
            {
                return true;
            }
        }

        return false;
    }

    /** A dead player that is back in the world: the same replay shows it again and records it from here. */
    private boolean tryRespawn(Replay replay, CaptureSession session, int tick, ClientWorld world)
    {
        for (PlayerEntity player : world.getPlayers())
        {
            if (player.getUuid().equals(session.entityUuid) && player.isAlive() && player.deathTime <= 0)
            {
                this.sessions.rebind(session, player.getId());
                session.timeline.respawned();
                session.lastFire = null;
                session.lastAggressive = null;
                MobDeathCapture.samplePose(session.last, player);
                MobDeathCapture.revive(replay, tick);
                this.record(replay, player, tick);
                MobDeathCapture.recordFire(replay, session, player, tick);

                return true;
            }
        }

        return false;
    }

    private static DeathTimeline.Observation observe(Entity entity)
    {
        if (entity == null)
        {
            return DeathTimeline.Observation.missing();
        }

        boolean living = entity instanceof LivingEntity;

        return DeathTimeline.Observation.of(living, entity.isAlive(), living ? ((LivingEntity) entity).deathTime : 0);
    }

    private void record(Replay replay, Entity entity, int tick)
    {
        /* A minecart is read with the turn it is drawn with on its rail, which on a curve is ahead of the one its entity holds */
        MCEntity wrapper = this.rails.read(entity);

        wrapper.update();

        /* A mob has no sticks, triggers or hotbar: only where it is, where it looks and what it does are written every tick, and what it holds when it changes */
        replay.keyframes.recordChanged(tick, wrapper, MOB_GROUPS);

        if (entity instanceof LivingEntity living)
        {
            recordEquipment(replay, living, tick);
            MobPoseCapture.record(replay, living, tick);
        }
    }

    /** What the mob wears and holds, written only when it is not what the tracks already say. */
    private static void recordEquipment(Replay replay, LivingEntity living, int tick)
    {
        recordSlot(replay.keyframes.mainHand, living.getEquippedStack(EquipmentSlot.MAINHAND), tick);
        recordSlot(replay.keyframes.offHand, living.getEquippedStack(EquipmentSlot.OFFHAND), tick);
        recordSlot(replay.keyframes.armorHead, living.getEquippedStack(EquipmentSlot.HEAD), tick);
        recordSlot(replay.keyframes.armorChest, living.getEquippedStack(EquipmentSlot.CHEST), tick);
        recordSlot(replay.keyframes.armorLegs, living.getEquippedStack(EquipmentSlot.LEGS), tick);
        recordSlot(replay.keyframes.armorFeet, living.getEquippedStack(EquipmentSlot.FEET), tick);
    }

    private static void recordSlot(KeyframeChannel<ItemStack> channel, ItemStack stack, int tick)
    {
        if (channel.isEmpty() ? !stack.isEmpty() : !ItemStack.areEqual(channel.interpolate(tick), stack))
        {
            /* The first keyframe is held from the start of the film: a mob that picks something up later must not have it in hand before */
            if (channel.isEmpty() && tick > 0)
            {
                channel.insert(tick - 1, ItemStack.EMPTY.copy());
            }

            channel.insert(tick, stack.copy());
        }
    }

    private static String label(Entity entity)
    {
        if (entity instanceof PlayerEntity player)
        {
            return player.getGameProfile().getName();
        }

        String id = Registries.ENTITY_TYPE.getId(entity.getType()).getPath();

        return id.isEmpty() ? entity.getName().getString() : id;
    }

    /** Shows the new replays in the film editor, when it is the film that is open. */
    static void refreshFilmUi(Film film)
    {
        MinecraftClient.getInstance().execute(() ->
        {
            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

            if (panel != null && panel.getData() == film)
            {
                panel.showRecordedReplays();
            }
        });
    }
}
