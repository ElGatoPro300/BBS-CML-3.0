package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;

import java.util.Iterator;

/**
 * Turns the mobs around a take into replays while a film is being recorded, and records them
 * every tick. The world side of the capture: it reads the game and writes the film, and leaves
 * every decision to the pure classes next to it ({@link CaptureSessions}, {@link DeathTimeline}).
 *
 * <p>Until the death phase (MC4) a mob that dies or vanishes simply ends its session: its replay
 * keeps the last pose it was recorded in.</p>
 */
public final class MobCaptureRecorder
{
    private final CaptureSessions sessions = new CaptureSessions();

    /** Whether the capture of mobs is on and a take of a film is running. */
    public static boolean isEnabled()
    {
        return BBSSettings.recordingAutoCaptureMobs.get();
    }

    public boolean isEmpty()
    {
        return this.sessions.isEmpty();
    }

    /** The replay of a captured entity, or -1. */
    public int replayIndexFor(int entityId)
    {
        return this.sessions.replayIndexFor(entityId);
    }

    /** Makes a replay of the entity at the tick and starts following it; false when it cannot be captured. */
    public boolean tryCapture(Film film, int tick, Entity target)
    {
        if (film == null || tick < 0 || !this.canCapture(target))
        {
            return false;
        }

        Form form = EntityFormCapture.capture(target);

        if (form == null)
        {
            return false;
        }

        int[] index = {-1};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();

            replay.form.set(form);
            replay.label.set(label(target));
            replay.category.set(Registries.ENTITY_TYPE.getId(target.getType()).toString());

            this.record(replay, target, tick);

            index[0] = replays.getList().indexOf(replay);
        });

        if (index[0] < 0)
        {
            return false;
        }

        CaptureSession session = new CaptureSession(target.getId(), index[0], target instanceof LivingEntity);

        this.updatePose(session, target);
        this.sessions.add(session);
        refreshFilmUi(film);

        return true;
    }

    /** Records every captured entity for the tick. */
    public void recordTick(Film film, int tick)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (film == null || world == null || tick < 0 || this.sessions.isEmpty())
        {
            return;
        }

        Iterator<CaptureSession> iterator = this.sessions.list().iterator();

        while (iterator.hasNext())
        {
            CaptureSession session = iterator.next();

            if (session.replayIndex < 0 || session.replayIndex >= film.replays.getList().size())
            {
                iterator.remove();
                this.sessions.forget(session.entityId);

                continue;
            }

            Entity entity = world.getEntityById(session.entityId);
            DeathTimeline.Step step = session.timeline.step(observe(entity));

            if (step.action() == DeathTimeline.Action.RECORD)
            {
                this.updatePose(session, entity);
                this.record(film.replays.getList().get(session.replayIndex), entity, tick);
            }
            else if (step.action() != DeathTimeline.Action.NONE)
            {
                iterator.remove();
                this.sessions.forget(session.entityId);
            }
        }
    }

    /** Ends the take: thins the recorded keyframes and forgets the sessions. */
    public void finish(Film film)
    {
        if (film != null)
        {
            for (CaptureSession session : this.sessions.list())
            {
                if (session.replayIndex >= 0 && session.replayIndex < film.replays.getList().size())
                {
                    for (KeyframeChannel<?> channel : film.replays.getList().get(session.replayIndex).keyframes.getChannels())
                    {
                        channel.simplify();
                    }
                }
            }
        }

        this.clear();
    }

    public void clear()
    {
        this.sessions.clear();
    }

    private boolean canCapture(Entity target)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return target != null
            && target != client.player
            && !(target instanceof ActorEntity)
            && !(target instanceof PlayerEntity)
            && !this.sessions.isCaptured(target.getId());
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
        MCEntity wrapper = new MCEntity(entity);

        wrapper.update();
        replay.keyframes.record(tick, wrapper, null);

        /* The look of the mob can change while it is recorded (a sheep is sheared): the form follows it */
        if (replay.form.get() instanceof MobForm form)
        {
            String nbt = EntityFormCapture.lookNbt(entity);

            if (!nbt.equals(form.mobNBT.get()))
            {
                form.mobNBT.set(nbt);
            }
        }
    }

    private void updatePose(CaptureSession session, Entity entity)
    {
        boolean living = entity instanceof LivingEntity;

        session.last.set(
            entity.getX(), entity.getY(), entity.getZ(),
            entity.getYaw(), entity.getPitch(),
            living ? ((LivingEntity) entity).getHeadYaw() : entity.getYaw(),
            living ? ((LivingEntity) entity).bodyYaw : entity.getYaw()
        );
    }

    private static String label(Entity entity)
    {
        String id = Registries.ENTITY_TYPE.getId(entity.getType()).getPath();

        return id.isEmpty() ? entity.getName().getString() : id;
    }

    /** Shows the new replays in the film editor, when it is the film that is open. */
    private static void refreshFilmUi(Film film)
    {
        MinecraftClient.getInstance().execute(() ->
        {
            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

            if (panel == null || panel.getData() != film || !(UIScreen.getCurrentMenu() instanceof UIDashboard))
            {
                return;
            }

            panel.replayEditor.replaysList.replays.refreshReplayList();
            panel.replayEditor.updateChannelsList();
            panel.getController().createEntities();
        });
    }
}
