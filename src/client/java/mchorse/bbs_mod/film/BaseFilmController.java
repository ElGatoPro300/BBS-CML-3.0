package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.entity.ActorAnimationAdapter;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.pov.PovAnchorPlayback;
import mchorse.bbs_mod.film.pov.PovParticlePlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Pair;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import io.netty.util.collection.IntObjectMap;

import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class BaseFilmController
{
    public final Film film;

    protected final FilmEntities entities = new FilmEntities();

    public boolean paused;
    public int exception = -1;

    /** The tick the entities were last moved to. */
    private int entityTick;

    private final FilmReplayMotionFx motionFx = new FilmReplayMotionFx();
    private final FilmRopeSounds ropeSounds = new FilmRopeSounds();
    private final FishingParticlePlayback fishingParticles = new FishingParticlePlayback();
    private final PovParticlePlayback povParticles = new PovParticlePlayback();
    private final ParticleEffectsPlayback particleEffects = new ParticleEffectsPlayback();
    private final ParticleGroupPlayback particleGroups = new ParticleGroupPlayback();

    /* Rendering helpers */

    public static void renderEntity(FilmControllerContext context)
    {
        FilmEntityRenderer.renderEntity(context);
    }

    public static Pair<Matrix4f, Float> getTotalMatrix(IntObjectMap<IEntity> entities, Anchor value, Matrix4f defaultMatrix, double cx, double cy, double cz, float transition, int i)
    {
        return FilmEntityRenderer.getTotalMatrix(entities, value, defaultMatrix, cx, cy, cz, transition, i);
    }

    public static Matrix4f getEntityMatrix(IntObjectMap<IEntity> entities, double cameraX, double cameraY, double cameraZ, Anchor anchor, Matrix4f defaultMatrix, float transition, int i)
    {
        return FilmEntityRenderer.getEntityMatrix(entities, cameraX, cameraY, cameraZ, anchor, defaultMatrix, transition, i);
    }

    public static Matrix4f getMatrixForRenderWithRotation(IEntity entity, double cameraX, double cameraY, double cameraZ, float tickDelta)
    {
        return FilmEntityRenderer.getMatrixForRenderWithRotation(entity, cameraX, cameraY, cameraZ, tickDelta);
    }

    /* Film controller */

    public BaseFilmController(Film film)
    {
        this.film = film;
    }

    public IntObjectMap<IEntity> getEntities()
    {
        return this.entities;
    }

    /** Whether the film is playing, and not parked, paused or dragged: what sounds that last over the clip ask for. */
    protected boolean isClockRunning()
    {
        return !this.paused;
    }

    public void togglePause()
    {
        this.paused = !this.paused;
    }

    public void createEntities()
    {
        this.entities.clear();
        this.motionFx.clear();
        this.ropeSounds.clear();
        this.fishingParticles.clear();
        this.particleEffects.clear();
        this.particleGroups.clear();

        if (this.film == null)
        {
            return;
        }

        int i = 0;

        for (Replay replay : this.film.replays.getList())
        {
            if (replay.enabled.get())
            {
                ClientWorld world = MinecraftClient.getInstance().world;
                IEntity entity = new StubEntity(world);

                entity.setForm(FormUtils.copy(replay.form.get()));

                if (entity.getForm() != null)
                {
                    entity.getForm().attachFilmVariables(() -> this.film.globalVariables);
                }

                replay.keyframes.apply(0, entity);
                entity.setPrevX(entity.getX());
                entity.setPrevY(entity.getY());
                entity.setPrevZ(entity.getZ());

                entity.setPrevYaw(entity.getYaw());
                entity.setPrevHeadYaw(entity.getHeadYaw());
                entity.setPrevPitch(entity.getPitch());
                entity.setPrevBodyYaw(entity.getBodyYaw());

                this.entities.put(i, entity);
            }

            i += 1;
        }

        FilmEvents.CREATED.invoker().onFilmCreated(this);
    }

    public abstract Map<String, Integer> getActors();

    public abstract int getTick();

    public boolean hasFinished()
    {
        return false;
    }

    public void update()
    {
        this.updateEntities(this.getTick());
    }

    /** The time of the film the entities are shown at. */
    protected double getEntityTime(float transition)
    {
        return this.entityTick - 1D + transition;
    }

    /** Whether the keyframes tell where the entity was. */
    protected boolean hasActorHistory(IEntity entity)
    {
        return true;
    }

    protected void updateEntities(int ticks)
    {
        this.entityTick = ticks;

        FilmEvents.TICK_BEFORE.invoker().onFilmTick(this, ticks);
        MorphMountSync.assignMountTargets(this.entities, this.film.replays.getList(), ticks);

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            List<Replay> replays = this.film.replays.getList();
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                int localTick = replay.getTick(ticks);

                this.feedRealMotion(replay, localTick, entity);
                this.updateEntityAndForm(replay, entity, localTick);
                this.applyReplay(replay, localTick, entity);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                        if (anEntity instanceof ActorEntity actor && actor.isAlive())
                        {
                            /* Force synchronize entity angles (incl. Replay Shake overlays). */
                            float syncTick = localTick;

                            actor.setYaw(FilmModifierPlayback.overlayEntityChannel(
                                "yaw", replay.keyframes.yaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setHeadYaw(FilmModifierPlayback.overlayEntityChannel(
                                "headYaw", replay.keyframes.headYaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setBodyYaw(FilmModifierPlayback.overlayEntityChannel(
                                "bodyYaw", replay.keyframes.bodyYaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setPitch(FilmModifierPlayback.overlayEntityChannel(
                                "pitch", replay.keyframes.pitch.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setSneaking(replay.keyframes.sneaking.interpolate(localTick) > 0);
                            actor.setSprinting(replay.keyframes.sprinting.interpolate(localTick) > 0);

                            /* The film draws the dust from the keyframes, so the body must not spray its own */
                            actor.setSuppressSprintParticles(true);
                            ActorAnimationAdapter.applyReplay(localTick, replay.keyframes, actor);
                            replay.applyClientActions(localTick, actor.getWrappingEntity(), this.film, this.isClockRunning());
                        }
                        else if (anEntity instanceof PlayerEntity player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            double prevX = replay.keyframes.x.interpolate(localTick - 1);
                            double prevY = replay.keyframes.y.interpolate(localTick - 1);
                            double prevZ = replay.keyframes.z.interpolate(localTick - 1);

                            player.setVelocity(x - prevX, y - prevY, z - prevZ);
                        }
                    }
                }

                if (!this.isFirstPersonReplay(replay) && this.shouldEmitReplayMotionFx(entity))
                {
                    this.motionFx.emitStubMotionFx(replay, localTick, entity, this.paused);
                }

                if (this.shouldEmitReplayMotionFx(entity))
                {
                    this.motionFx.emitItemUseParticles(replay, localTick, entity, this.paused);
                }
            }
        }

        /* Every replay is applied: the riders can follow the place their mounts are at now */
        MorphMountSync.syncMountedState(this.entities, this.film.replays.getList(), ticks);
        this.playRopeSounds(ticks);

        FilmEvents.TICK_AFTER.invoker().onFilmTick(this, ticks);
    }

    /** After every replay is in place: the end of a line can be on any of them. */
    private void playRopeSounds(int ticks)
    {
        List<Replay> replays = this.film.replays.getList();

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            Replay replay = CollectionUtils.getSafe(replays, entry.getKey());

            if (replay != null && this.canUpdate(entry.getKey(), replay, entry.getValue(), UpdateMode.UPDATE)
                && this.shouldEmitReplayMotionFx(entry.getValue()))
            {
                this.ropeSounds.play(replay, replay.getTick(ticks), entry.getValue(), this.entities, replays, this.paused);
            }
        }
    }

    /**
     * Whether the replay is the first person one of this playback: the bound player moves
     * itself then. Only a playback by command has one; the film editor ignores the option.
     */
    protected boolean isFirstPersonReplay(Replay replay)
    {
        return replay.fp.get();
    }

    /**
     * Whether keyframe sprint dust and step sounds may be emitted for this replay
     * entity. The film editor turns it off for the entity under actor control.
     */
    protected boolean shouldEmitReplayMotionFx(IEntity entity)
    {
        return true;
    }

    /**
     * The vanilla hurt camera and overlay read the local player's hurt time, and first
     * person hides the replay body, so the keyframed damage goes onto the bound player.
     * A live hit is kept only when the actor damage settings allow it.
     */
    private void syncFirstPersonHurt(ClientPlayerEntity player, IEntity entity)
    {
        int hurt = entity.getHurtTimer();

        player.hurtTime = BBSSettings.replayActorDamageFlash.get() || BBSSettings.replayActorDamageAnimation.get() ? Math.max(player.hurtTime, hurt) : hurt;

        if (player.hurtTime > 0 && player.maxHurtTime < player.hurtTime)
        {
            player.maxHurtTime = Math.max(10, player.hurtTime);
        }
    }

    public void updateEndWorld()
    {
        int ticks = this.getTick();

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            List<Replay> replays = this.film.replays.getList();
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                int localTick = replay.getTick(ticks);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                        if (anEntity instanceof PlayerEntity player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            boolean sneaking = replay.keyframes.sneaking.interpolate(localTick) > 0;

                            Vec3d pos = player.getEntityPos();

                            player.move(MovementType.SELF, new Vec3d(x - pos.x, y - pos.y, z - pos.z));
                            player.setPosition(x, y, z);

                            player.setSneaking(sneaking);
                            player.setOnGround(replay.keyframes.grounded.interpolate(localTick) > 0);

                            if (player instanceof ClientPlayerEntityAccessor accessor)
                            {
                                accessor.bbs$setIsSneakingPose(sneaking);
                            }

                            if (player instanceof ClientPlayerEntity playerEntity && playerEntity.input != null)
                            {
                                PlayerInput current = playerEntity.input.playerInput != null ? playerEntity.input.playerInput : PlayerInput.DEFAULT;
                                playerEntity.input.playerInput = new PlayerInput(current.forward(), current.backward(), current.left(), current.right(), current.jump(), sneaking, current.sprint());
                            }

                            player.fallDistance = replay.keyframes.fall.interpolate(localTick).floatValue();

                            if (replay.fp.get() && player instanceof ClientPlayerEntity local)
                            {
                                ItemUseRenderState.syncLocalPlayer(local, entity);
                                this.syncFirstPersonHurt(local, entity);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * The update of the entity measures the swing of the limbs from the distance it moved. A Step on the movement makes that distance
     * a jump on one tick and nothing on the others, so the swing would not be the one of the real movement and the snapshot the Step
     * holds (and the Trail bakes) would have another amplitude and phase. The update is given the real distance instead; the stepped
     * position is applied right after it.
     */
    protected void feedRealMotion(Replay replay, int tick, IEntity entity)
    {
        if (!ModifiersFeatures.isEnabled() || !this.replayDrivesEntity(entity) || entity.getForm() == null)
        {
            return;
        }

        ReplayKeyframes.ChannelTime movement = FilmModifierPlayback.movementTime(replay, entity.getForm());

        if (!movement.steps("x", tick) && !movement.steps("z", tick))
        {
            return;
        }

        entity.setPosition(replay.keyframes.x.interpolate(tick - 1), entity.getY(), replay.keyframes.z.interpolate(tick - 1));
        entity.setPrevX(replay.keyframes.x.interpolate(tick - 2));
        entity.setPrevZ(replay.keyframes.z.interpolate(tick - 2));
    }

    protected void updateEntityAndForm(Replay replay, IEntity entity, int tick)
    {
        /* The age is the clock of the procedural animations: it follows the timeline, so it is never held */
        entity.setAge(replay.keyframes.getAge(tick));
        entity.update();
        replay.keyframes.applyAnimationClock(tick, entity);

        if (entity.getForm() != null)
        {
            entity.getForm().update(entity);
        }
    }

    protected void applyReplay(Replay replay, int ticks, IEntity entity)
    {
        /* A Step Interpolation steps the movement of the entity only when the film is what moves it */
        replay.keyframes.apply(ticks, entity, null, this.replayDrivesEntity(entity) ? FilmModifierPlayback.movementTime(replay, entity.getForm()) : ReplayKeyframes.ChannelTime.NONE);
        FilmModifierPlayback.applyEntityChannels(entity, replay, ticks);
        replay.applyClientActions(ticks, entity, this.film, this.isClockRunning());
    }

    public void startRenderFrame(float transition)
    {
        Map<String, Integer> actors = this.getActors();

        this.entities.startFrame();

        /* 4k-a: clear-all-then-rearm so skipped/paused replays leave no stale
         * FILM_REPLAY frame (including nested body-part forms). */
        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            this.entities.setGroupTransform(i, GroupApplication.transform(replay, replay.getTick(this.getTick()) + this.getTransition(entity, transition)));
            FilmModifierPlayback.clearTree(entity.getForm());
            this.clearActorOrMorphPlayback(actors, replay);
        }

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.PROPERTIES))
            {
                continue;
            }

            float delta = this.getTransition(entity, transition);
            int tick = replay.getTick(this.getTick());

            /* Apply property */
            Form form1 = entity.getForm();
            float propertyTick = tick + delta;

            FilmModifierPlayback.applyProperties(replay, form1, propertyTick);
            FilmModifierPlayback.apply(form1, replay, propertyTick);

            /* Replay entity-channel Shake at the same fractional tick as Form/Limb, and only for the tracks it is bound to: writing the
             * transform of every entity here froze its walking animation and overwrote the actor the player controls. */
            Set<String> tracks = this.replayDrivesEntity(entity) ? FilmModifierPlayback.entityTransformTracks(replay) : Set.of();

            FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, propertyTick, tracks);

            if (actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null)
                {
                    Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                    if (anEntity instanceof ActorEntity actor && actor.isAlive())
                    {
                        Form form = actor.getForm();

                        FilmModifierPlayback.applyProperties(replay, form, propertyTick);
                        FilmModifierPlayback.apply(form, replay, propertyTick);

                        if (this.replayDrivesEntity(entity) && FilmModifierPlayback.touchesAngles(tracks))
                        {
                            this.syncActorAngles(actor, replay, propertyTick);
                        }
                    }
                    else if (anEntity instanceof PlayerEntity player)
                    {
                        Morph morph = Morph.getMorph(player);

                        if (morph != null)
                        {
                            Form form = morph.getForm();

                            FilmModifierPlayback.applyProperties(replay, form, propertyTick);
                            FilmModifierPlayback.apply(form, replay, propertyTick);
                        }

                        this.syncPlayerAngles(player, replay, propertyTick);
                    }
                }
            }
        }
    }

    /**
     * Render-path angle sync: sample once at fractional {@code tick}
     * ({@code floor + partial}) and pin prev=current so the entity render lerp
     * does not blend a second partial-tick (Replay Shake choppiness).
     */
    private void syncActorAngles(ActorEntity actor, Replay replay, float tick)
    {
        float yaw = FilmModifierPlayback.overlayEntityChannel(
            "yaw", replay.keyframes.yaw.interpolate(tick).floatValue(), replay, tick
        );
        float pitch = FilmModifierPlayback.overlayEntityChannel(
            "pitch", replay.keyframes.pitch.interpolate(tick).floatValue(), replay, tick
        );
        float headYaw = FilmModifierPlayback.overlayEntityChannel(
            "headYaw", replay.keyframes.headYaw.interpolate(tick).floatValue(), replay, tick
        );
        float bodyYaw = FilmModifierPlayback.overlayEntityChannel(
            "bodyYaw", replay.keyframes.bodyYaw.interpolate(tick).floatValue(), replay, tick
        );

        actor.setYaw(yaw);
        actor.setPitch(pitch);
        actor.setHeadYaw(headYaw);
        actor.setBodyYaw(bodyYaw);
        actor.lastYaw = yaw;
        actor.lastPitch = pitch;
        actor.lastHeadYaw = headYaw;
        actor.lastBodyYaw = bodyYaw;
    }

    private void syncPlayerAngles(PlayerEntity player, Replay replay, float tick)
    {
        float yawHead = FilmModifierPlayback.overlayEntityChannel(
            "headYaw", replay.keyframes.headYaw.interpolate(tick).floatValue(), replay, tick
        );
        float yawBody = FilmModifierPlayback.overlayEntityChannel(
            "bodyYaw", replay.keyframes.bodyYaw.interpolate(tick).floatValue(), replay, tick
        );
        float pitch = FilmModifierPlayback.overlayEntityChannel(
            "pitch", replay.keyframes.pitch.interpolate(tick).floatValue(), replay, tick
        );

        player.setYaw(yawHead);
        player.setHeadYaw(yawHead);
        player.setPitch(pitch);
        player.setBodyYaw(yawBody);
        player.lastYaw = yawHead;
        player.lastHeadYaw = yawHead;
        player.lastPitch = pitch;
        player.lastBodyYaw = yawBody;
    }

    private void clearActorOrMorphPlayback(Map<String, Integer> actors, Replay replay)
    {
        if (actors == null || replay == null)
        {
            return;
        }

        Integer entityId = actors.get(replay.getId());

        if (entityId == null || MinecraftClient.getInstance().world == null)
        {
            return;
        }

        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

        if (anEntity instanceof ActorEntity actor && actor.isAlive())
        {
            FilmModifierPlayback.clearTree(actor.getForm());
        }
        else if (anEntity instanceof PlayerEntity player)
        {
            Morph morph = Morph.getMorph(player);

            if (morph != null)
            {
                FilmModifierPlayback.clearTree(morph.getForm());
            }
        }
    }

    public float getTransition(IEntity entity, float transition)
    {
        return this.paused ? 0F : transition;
    }

    public ActorReplayPresentation.Sample getActorSample(ActorEntity actor, float transition)
    {
        /* Home keeps an editor controller without a loaded film. World actors still render there. */
        if (this.film == null)
        {
            return null;
        }

        Map<String, Integer> actors = this.getActors();

        if (actors == null)
        {
            return null;
        }

        List<Replay> replays = this.film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);
            Integer id = actors.get(replay.getId());
            IEntity entity = this.entities.get(i);

            if (id != null && id == actor.getId() && replay.enabled.get() && entity != null
                && this.canUpdate(i, replay, entity, UpdateMode.RENDER))
            {
                return new ActorReplayPresentation.Sample(replay, entity, this.entities, this.getTransition(entity, transition), replay.getTick(this.getTick()));
            }
        }

        return null;
    }

    /** Whether the keyframes of the replay (and the modifiers over them) decide the transform of the entity, or the player does. */
    protected boolean replayDrivesEntity(IEntity entity)
    {
        return true;
    }

    public boolean canUpdate(int i, Replay replay, IEntity entity, UpdateMode updateMode)
    {
        if (this.paused && (updateMode == UpdateMode.UPDATE))
        {
            return false;
        }

        return i != this.exception && replay != null && replay.enabled.get();
    }

    public void render(WorldRenderContext context)
    {
        GlStateManager._enableDepthTest();
        Gizmo.INSTANCE.forgetPlacement();

        this.renderShadowCasters(context);
        FilmEvents.RENDER_AFTER.invoker().onFilmRender(this, context);
    }

    public void renderShadowCasters(WorldRenderContext context)
    {
        this.entities.drawPass(() -> this.renderEntities(context));
    }

    private void renderEntities(WorldRenderContext context)
    {
        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.RENDER))
            {
                continue;
            }

            this.renderEntity(context, replay, entity);
        }
    }

    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.current(MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false));

        if (pov != null && pov.film() == this.film && !BBSRendering.isIrisShadowPass())
        {
            if (pov.hides(replay))
            {
                if (pov.ropes())
                {
                    this.renderFirstPersonRopes(context, replay, entity);
                }

                return;
            }

            if (PovAnchorPlayback.shouldRenderInHandPass(pov, this.entities, replay))
            {
                return;
            }
        }

        if (!replay.actor.get())
        {
            FilmControllerContext filmContext = getFilmControllerContext(context, replay, entity);

            filmContext.transition = getTransition(entity, MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false));

            renderEntity(filmContext);
        }
    }

    /** The replay whose eyes the film is seen with is not drawn, its ropes are. */
    protected void renderFirstPersonRopes(WorldRenderContext context, Replay replay, IEntity entity)
    {
        float transition = getTransition(entity, MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false));

        RopeRenderer.renderFirstPerson(this.film.replays.getList(), this.entities, replay, entity,
            replay.getTick(this.getTick()) + transition, MinecraftClient.getInstance().gameRenderer.getCamera(), transition);
    }

    protected FilmControllerContext getFilmControllerContext(WorldRenderContext context, Replay replay, IEntity entity)
    {
        return FilmControllerContext.instance
            .setup(this.entities, entity, replay, context)
            .animationTick(replay.getTick(this.getTick()))
            .shadow(replay.shadow.get(), replay)
            .nameTag(replay.nameTag.get())
            .relative(replay.isCameraRelative());
    }

    public void shutdown()
    {
        this.povParticles.clear();
        this.fishingParticles.clear();
        this.particleEffects.clear();
        this.particleGroups.clear();
        FilmEvents.SHUTDOWN.invoker().onFilmShutdown(this);
    }

    public void collectPovParticles(List<Particle> particles, float transition)
    {
        this.povParticles.collect(this, particles, transition);
        this.fishingParticles.collect(this, particles, transition);
        this.particleEffects.collect(this, particles, transition);
        this.particleGroups.collect(this, particles, transition);
    }

    public static enum UpdateMode
    {
        UPDATE, RENDER, PROPERTIES;
    }
}
