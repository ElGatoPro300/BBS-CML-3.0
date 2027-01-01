package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.CapturedMobs;
import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.EntityTrackingSoundInstanceAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Hides and silences the entities of the world that a film already plays with replays, while it is open in the editor, playing or being
 * recorded over, so they are not seen twice. Nothing is done to them: they are where they were, and are seen again when the film ends.
 * An entity is told by its UUID, which the form of its replay keeps. What the running take is capturing is still seen, and so are the
 * other players.
 */
public final class CapturedEntityHider
{
    /** How far, in blocks, a sound can be from an entity and still be its own: the client lags a little behind the server. */
    private static final double SOUND_DISTANCE = 1.5D;
    /** How much closer than any other entity it has to be: the actor of a replay starts right where the real mob is. */
    private static final double SOUND_MARGIN = 0.25D;

    private static Films films;
    private static Set<UUID> hidden = Set.of();
    /** The UUID in each text of NBT of the last tick, so a text is read once and not at every tick. */
    private static Map<String, Optional<UUID>> read = new HashMap<>();

    private CapturedEntityHider()
    {}

    /** Looks at every tick for the films that are on, as their replays can change. */
    public static void update(Films current)
    {
        Set<UUID> uuids = new HashSet<>();
        Map<String, Optional<UUID>> texts = new HashMap<>();

        films = current;

        if (BBSSettings.recordingHideCapturedEntities.get())
        {
            BaseFilmController editor = Films.getActiveEditor();
            Recorder recorder = current.getRecorder();

            for (BaseFilmController controller : current.getControllers())
            {
                collect(controller.film, uuids, texts);
            }

            collect(editor == null ? null : editor.film, uuids, texts);
            collect(recorder == null ? null : recorder.film, uuids, texts);
        }

        hidden = uuids;
        read = texts;
    }

    private static void collect(Film film, Set<UUID> uuids, Map<String, Optional<UUID>> texts)
    {
        if (film == null)
        {
            return;
        }

        for (Replay replay : film.replays.getList())
        {
            if (replay.form.get() instanceof MobForm form)
            {
                String nbt = form.mobNBT.get();
                Optional<UUID> known = read.get(nbt);
                Optional<UUID> uuid = texts.computeIfAbsent(nbt, (text) -> known != null ? known : Optional.ofNullable(CapturedMobs.uuidOf(text)));

                uuid.ifPresent(uuids::add);
            }
        }
    }

    /** Whether an entity is not drawn. The entity that a mob form draws has the same UUID, but is not in the world. */
    public static boolean hides(Entity entity)
    {
        return !hidden.isEmpty() && hidden.contains(entity.getUUID()) && !(entity instanceof Player)
            && entity.level() instanceof ClientLevel world && world.getEntity(entity.getId()) == entity && !isBeingCaptured(entity);
    }

    private static boolean isBeingCaptured(Entity entity)
    {
        Recorder recorder = films.getRecorder();

        return films.getEditorMobCapture().replayIndexFor(entity.getId()) >= 0
            || recorder != null && recorder.getMobCapture().replayIndexFor(entity.getId()) >= 0;
    }

    /** Whether a sound that is about to start is one that a hidden entity makes. Most of them come with a place and no entity: it is of the closest one. */
    public static boolean silences(SoundInstance sound)
    {
        Minecraft client = Minecraft.getInstance();

        if (hidden.isEmpty() || client.level == null || !client.isSameThread() || ClientSoundBridge.isPlaying() || sound.isRelative())
        {
            return false;
        }

        if (sound instanceof EntityBoundSoundInstance tracking)
        {
            return hides(((EntityTrackingSoundInstanceAccessor) tracking).bbs$getEntity());
        }

        if (!MobSoundFilter.isEntityCategory(sound.getSource().name()))
        {
            return false;
        }

        Vec3 place = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        double closest = SOUND_DISTANCE;
        double other = Double.MAX_VALUE;

        /* The box is wider than the distance: an entity can be drawn behind where the server has it */
        for (Entity entity : client.level.getEntities((Entity) null, AABB.ofSize(place, 8D, 8D, 8D), (entity) -> true))
        {
            double distance = distance(entity, place);

            if (hides(entity))
            {
                closest = Math.min(closest, distance);
            }
            else
            {
                other = Math.min(other, distance);
            }
        }

        return closest < SOUND_DISTANCE && closest + SOUND_MARGIN < other;
    }

    /** The distance to where the server has the entity, or to where it is drawn when that is closer (a rider only has the second). */
    private static double distance(Entity entity, Vec3 place)
    {
        return Math.min(entity.getPositionCodec().decode(0L, 0L, 0L).distanceTo(place), entity.position().distanceTo(place));
    }
}
