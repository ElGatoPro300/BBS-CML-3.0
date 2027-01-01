package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.FilmModifierPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.EditedBones;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.ValueOnionSkin;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class FilmEditorController extends BaseFilmController
{
    public UIFilmController controller;

    private int lastTick;

    /** Ticks the playhead moved this update while paused, in either direction; 0 when it did not move. */
    private int pausedAnimationSteps;
    private boolean wasRunnerRunning;

    /** The age offset an actor that animates while parked already has: its age counts on its own. */
    private final Map<IEntity, Integer> liveAgeOffsets = new IdentityHashMap<>();

    public FilmEditorController(Film film, UIFilmController controller)
    {
        super(film);

        this.controller = controller;
    }

    @Override
    public Map<String, Integer> getActors()
    {
        return this.controller.getActors();
    }

    @Override
    public int getTick()
    {
        return this.controller.panel.getCursor();
    }

    @Override
    protected void updateEntities(int ticks)
    {
        boolean running = this.controller.panel.getRunner().isRunning();

        ticks = this.getTick() + (running ? 1 : 0);
        this.pausedAnimationSteps = 0;

        if (!this.controller.isPlaying())
        {
            this.pausedAnimationSteps = Math.abs(ticks - this.lastTick);

            /* Play applies at cursor + 1 and pause drops that + 1. That single tick is not
             * a scrub: treating it as one would swing the limbs of every actor on pause. */
            if (this.wasRunnerRunning && !running && this.pausedAnimationSteps == 1)
            {
                this.pausedAnimationSteps = 0;
            }
        }

        super.updateEntities(ticks);

        /* Stubs do not update while paused. After a swipe ends, settle the stale hand
         * swing so the wrapped progress cannot block the procedural idle */
        if (!this.controller.isPlaying())
        {
            for (IEntity entity : this.getEntities().values())
            {
                if (entity instanceof StubEntity stub)
                {
                    stub.settleFinishedHandSwing();
                }
            }
        }

        this.lastTick = ticks;
        this.wasRunnerRunning = running;
    }

    @Override
    protected double getEntityTime(float transition)
    {
        /* While the film is parked the entities are right at the tick, they don't come from the one before */
        return super.getEntityTime(this.wasRunnerRunning ? transition : 1F);
    }

    @Override
    protected boolean hasActorHistory(IEntity entity)
    {
        return entity != this.controller.getControlled();
    }

    @Override
    protected boolean isClockRunning()
    {
        return this.controller.isPlaying();
    }

    @Override
    protected void updateEntityAndForm(Replay replay, IEntity entity, int tick)
    {
        boolean isPlaying = this.controller.isPlaying();
        boolean isActor = !(entity instanceof MCEntity);

        if (isPlaying && isActor)
        {
            super.updateEntityAndForm(replay, entity, tick);
            this.liveAgeOffsets.put(entity, replay.keyframes.getAge(tick) - tick);
        }
    }

    @Override
    protected void applyReplay(Replay replay, int ticks, IEntity entity)
    {
        List<String> groups = this.controller.getRecordingGroups();
        boolean isPlaying = this.controller.isPlaying();
        boolean isActor = !(entity instanceof MCEntity);

        /* Where the stub stood before this tick moved it: scrubbing swings the limbs by the
         * distance between that spot and the new one, forward or backward */
        double scrubFromX = entity.getX();
        double scrubFromY = entity.getY();
        double scrubFromZ = entity.getZ();

        if (entity != this.controller.getControlled() || (this.controller.isRecording() && this.controller.getRecordingCountdown() <= 0 && groups != null))
        {
            boolean controlled = entity == this.controller.getControlled();

            replay.keyframes.apply(ticks, entity, controlled ? groups : null, controlled ? ReplayKeyframes.ChannelTime.NONE : FilmModifierPlayback.movementTime(replay, entity.getForm()));
            FilmModifierPlayback.applyEntityChannels(entity, replay, ticks);
            replay.applyClientActions(ticks, entity, this.film, isPlaying);
        }

        if (entity == this.controller.getControlled() && this.controller.isRecording() && this.controller.panel.getRunner().isRunning())
        {
            replay.keyframes.record(this.controller.panel.getCursor(), entity, groups);
        }

        ticks = this.getTick() + (this.controller.panel.getRunner().isRunning() ? 1 : 0);

        /* Special pausing logic */
        if (!isPlaying && isActor)
        {
            /* With "Pause actor animations with timeline" off, actor replays keep
             * animating in real time while the timeline is parked: one step per tick */
            boolean live = this.animatesParked(replay);
            boolean scrubbing = !live && this.pausedAnimationSteps > 0;

            entity.setPrevX(scrubbing ? scrubFromX : entity.getX());
            entity.setPrevY(scrubbing ? scrubFromY : entity.getY());
            entity.setPrevZ(scrubbing ? scrubFromZ : entity.getZ());
            entity.setPrevYaw(entity.getYaw());
            entity.setPrevHeadYaw(entity.getHeadYaw());
            entity.setPrevBodyYaw(entity.getBodyYaw());
            entity.setPrevPitch(entity.getPitch());

            int diff = this.pausedAnimationSteps;
            boolean runInPlace = live && BBSSettings.replayActorPausedRunInPlace.get();

            if (live)
            {
                diff = Math.max(diff, 1);
            }

            while (diff > 0)
            {
                if (runInPlace)
                {
                    /* Feed the keyframed velocity as displacement, so the limb swing
                     * keeps looping the run/walk of the keyframe under the playhead */
                    entity.setPrevX(entity.getX() - entity.getVelocity().x);
                    entity.setPrevZ(entity.getZ() - entity.getVelocity().z);
                }

                entity.update();

                if (entity.getForm() != null)
                {
                    entity.getForm().update(entity);
                }

                diff -= 1;
            }
        }
    }

    @Override
    public void startRenderFrame(float transition)
    {
        this.syncPausedEntityTransforms();

        super.startRenderFrame(transition);
    }

    /**
     * Re-evaluates entity transforms from replay keyframes on render frames while paused
     * so dragging the world gizmo or editing keyframes moves at render FPS instead of 20 TPS.
     */
    private void syncPausedEntityTransforms()
    {
        if (this.film == null || this.controller.isPlaying() || this.getTick() != this.lastTick)
        {
            return;
        }

        List<Replay> replays = this.film.replays.getList();

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = CollectionUtils.getSafe(replays, i);

            /* An undo can take replays out of the film before the entities are made again */
            if (replay != null && !(entity instanceof MCEntity) && entity != this.controller.getControlled())
            {
                this.syncPausedAge(replay, entity, replay.getTick(this.getTick()));
            }

            if (replay == null || !this.canUpdate(i, replay, entity, UpdateMode.PROPERTIES) || !this.replayDrivesEntity(entity) || entity instanceof MCEntity)
            {
                continue;
            }

            int localTick = replay.getTick(this.getTick());
            ReplayKeyframes.ChannelTime time = FilmModifierPlayback.movementTime(replay, entity.getForm());

            this.applyPausedEntityTransform(replay, localTick, entity, time);
            FilmModifierPlayback.applyEntityChannels(entity, replay, localTick);
        }
    }

    /** Shows an edit of the age offset at once, without playing the film. */
    private void syncPausedAge(Replay replay, IEntity entity, int tick)
    {
        int age = replay.keyframes.getAge(tick);

        if (this.animatesParked(replay))
        {
            Integer before = this.liveAgeOffsets.put(entity, age - tick);

            entity.setAge(entity.getAge() + age - tick - (before == null ? 0 : before));

            if (entity instanceof StubEntity stub)
            {
                stub.setAnimationSpeed(replay.keyframes.getAnimationSpeed(tick));
            }
        }
        else
        {
            /* One past the tick, as the update of the entity leaves it */
            entity.setAge(age + 1);
            replay.keyframes.applyAnimationClock(tick, entity);
        }
    }

    /** Whether the actor of the replay keeps animating while the timeline is parked. */
    private boolean animatesParked(Replay replay)
    {
        return replay.actor.get() && !BBSSettings.replayActorPauseAnimations.get();
    }

    private void applyPausedEntityTransform(Replay replay, int tick, IEntity entity, ReplayKeyframes.ChannelTime time)
    {
        double x = replay.keyframes.x.interpolate(time.of("x", tick));
        double y = replay.keyframes.y.interpolate(time.of("y", tick));
        double z = replay.keyframes.z.interpolate(time.of("z", tick));
        float yaw = replay.keyframes.yaw.interpolate(time.of("yaw", tick)).floatValue();
        float pitch = replay.keyframes.pitch.interpolate(time.of("pitch", tick)).floatValue();
        float headYaw = replay.keyframes.headYaw.interpolate(time.of("headYaw", tick)).floatValue();
        float bodyYaw = replay.keyframes.bodyYaw.interpolate(time.of("bodyYaw", tick)).floatValue();

        entity.setPosition(x, y, z);
        entity.setPrevX(x);
        entity.setPrevY(y);
        entity.setPrevZ(z);

        entity.setYaw(yaw);
        entity.setPitch(pitch);
        entity.setHeadYaw(headYaw);
        entity.setBodyYaw(bodyYaw);

        entity.setPrevYaw(yaw);
        entity.setPrevPitch(pitch);
        entity.setPrevHeadYaw(headYaw);
        entity.setPrevBodyYaw(bodyYaw);
    }

    @Override
    protected boolean isFirstPersonReplay(Replay replay)
    {
        return false;
    }

    @Override
    protected boolean shouldEmitReplayMotionFx(IEntity entity)
    {
        return !this.controller.isControlling() || entity != this.controller.getControlled();
    }

    @Override
    public float getTransition(IEntity entity, float transition)
    {
        boolean current = this.isCurrent(entity) && this.controller.isControlling();
        float delta = !this.controller.isPlaying() && !current ? 0F : transition;

        return delta;
    }

    @Override
    protected boolean replayDrivesEntity(IEntity entity)
    {
        /* The same rule as the keyframes of the replay: the controlled actor follows the player, unless it is being recorded */
        return entity != this.controller.getControlled()
            || (this.controller.isRecording() && this.controller.getRecordingCountdown() <= 0 && this.controller.getRecordingGroups() != null);
    }

    @Override
    public boolean canUpdate(int i, Replay replay, IEntity entity, UpdateMode updateMode)
    {
        return super.canUpdate(i, replay, entity, updateMode)
            || this.controller.getPovMode() != UIFilmController.CAMERA_MODE_FIRST_PERSON
            || !this.isCurrent(entity)
            || !this.controller.orbit.enabled;
    }

    @Override
    protected void renderEntity(AbstractLevelRenderContext context, Replay replay, IEntity entity)
    {
        boolean current = this.isCurrent(entity);

        /* While the replay is being controlled the player is it, and the leads of the world are the ones to see */
        if (this.controller.getPovMode() == UIFilmController.CAMERA_MODE_FIRST_PERSON && current
            && !this.controller.isControlling() && !BBSRendering.isIrisShadowPass())
        {
            PovPlaybackFrame pov = PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

            if (pov == null ? replay.pov.ropes.get() : pov.ropes())
            {
                this.renderFirstPersonRopes(context, replay, entity);
            }
        }

        if (!(this.controller.getPovMode() == UIFilmController.CAMERA_MODE_FIRST_PERSON && current))
        {
            super.renderEntity(context, replay, entity);

            if (replay.actor.get() && current && this.controller.isReplayGizmoActive())
            {
                BaseFilmController.renderEntity(this.getFilmControllerContext(context, replay, entity)
                    .shadow(false, 0F).nameTag(""));
            }
        }

        boolean isPlaying = this.controller.isPlaying();
        int ticks = replay.getTick(this.getTick());
        ValueOnionSkin onionSkin = this.controller.getOnionSkin();
        BaseValue value = replay.properties.get(onionSkin.group.get());

        if (value == null)
        {
            value = replay.properties.get("pose");
        }

        if (value instanceof KeyframeChannel<?> pose && entity instanceof StubEntity)
        {
            boolean canRender = onionSkin.enabled.get();

            if (!onionSkin.all.get())
            {
                canRender = canRender && current;
            }

            if (canRender)
            {
                KeyframeSegment<?> segment = pose.findSegment(ticks);

                if (segment != null)
                {
                    this.renderOnion(replay, pose.getKeyframes().indexOf(segment.a), -1, pose, onionSkin.preColor.get(), onionSkin.preFrames.get(), context, isPlaying, entity);
                    this.renderOnion(replay, pose.getKeyframes().indexOf(segment.b), 1, pose, onionSkin.postColor.get(), onionSkin.postFrames.get(), context, isPlaying, entity);

                    replay.keyframes.apply(ticks, entity);
                    FilmModifierPlayback.applyEntityChannels(entity, replay, ticks);
                    float tick = ticks + this.getTransition(entity, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
                    Form form = entity.getForm();
                    replay.properties.applyProperties(form, tick);

                    if (!isPlaying)
                    {
                        entity.setPrevX(entity.getX());
                        entity.setPrevY(entity.getY());
                        entity.setPrevZ(entity.getZ());
                        entity.setPrevYaw(entity.getYaw());
                        entity.setPrevHeadYaw(entity.getHeadYaw());
                        entity.setPrevBodyYaw(entity.getBodyYaw());
                        entity.setPrevPitch(entity.getPitch());
                    }
                }
            }
        }
    }

    private void renderOnion(Replay replay, int index, int direction, KeyframeChannel<?> pose, int color, int frames, AbstractLevelRenderContext context, boolean isPlaying, IEntity entity)
    {
        List<? extends Keyframe<?>> keyframes = pose.getKeyframes();
        float alpha = Colors.getA(color);

        for (; CollectionUtils.inRange(keyframes, index) && frames > 0; index += direction)
        {
            Keyframe<?> keyframe = keyframes.get(index);

            if (keyframe.getTick() == this.getTick())
            {
                continue;
            }

            int tick1 = (int) keyframe.getTick();
            replay.keyframes.apply(tick1, entity);
            FilmModifierPlayback.applyEntityChannels(entity, replay, tick1);
            float tick = (int) keyframe.getTick();
            Form form = entity.getForm();
            replay.properties.applyProperties(form, tick);

            BaseFilmController.renderEntity(FilmControllerContext.instance
                .setup(this.getEntities(), entity, replay, context)
                .animationTick(tick)
                .ghost()
                .color(Colors.setA(color, alpha))
                .transition(0F));

            frames -= 1;
            alpha *= alpha;
        }
    }

    @Override
    protected FilmControllerContext getFilmControllerContext(AbstractLevelRenderContext context, Replay replay, IEntity entity)
    {
        Pair<String, TransformSpace> bone = this.isCurrent(entity) && !this.controller.panel.recorder.isRecording() ? this.controller.getBone() : null;
        String aBone = bone == null ? null : bone.a;
        boolean local = bone != null && bone.b.placesOnOwnFrame();
        String aBone2 = null;
        boolean local2 = false;

        EditedBones.set(entity.getForm(), this.isCurrent(entity) ? this.controller.getEditedBone() : null);

        if (replay.axesPreview.get())
        {
            aBone2 = replay.axesPreviewBone.get();
            local2 = true;
        }

        if (this.controller.panel.recorder.isRecording())
        {
            aBone = null;
            local = false;
            aBone2 = null;
            local2 = false;
        }

        return super.getFilmControllerContext(context, replay, entity)
            .transition(this.getTransition(entity, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)))
            .bone(aBone, local)
            .replayGizmo(this.isCurrent(entity) && this.controller.isReplayGizmoActive())
            .space(bone == null ? TransformSpace.LOCAL : bone.b)
            .view(this.controller.panel.lastView)
            .bone2(aBone2, local2);
    }

    private boolean isCurrent(IEntity entity)
    {
        return entity == this.controller.getCurrentEntity();
    }
}
