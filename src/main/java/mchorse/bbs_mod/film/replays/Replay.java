package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Replay extends ValueGroup
{
    public final ValueString stableId = new ValueString("stable_id", "");
    public final ValueForm form = new ValueForm("form");
    public final ReplayKeyframes keyframes = new ReplayKeyframes("keyframes");
    public final FormProperties properties = new FormProperties("properties");
    public final ReplayPov pov = new ReplayPov("pov");
    public final Clips actions = new Clips("actions", BBSMod.getFactoryActionClips());

    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    /**
     * Single-level folder name for the replay list (empty = root). No {@code /} — see {@link #normalizeCategory(String)}.
     */
    public final ValueString category = new ValueString("category", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueString nameTag = new ValueString("name_tag", "");
    public final ValueBoolean shadow = new ValueBoolean("shadow", true);
    public final ValueFloat shadowSize = new ValueFloat("shadow_size", 0.5F);
    public final ValueInt looping = new ValueInt("looping", 0);

    public final ValueBoolean faithfulInventory = new ValueBoolean("faithful_inventory", false);
    public final ValueBoolean faithfulItems = new ValueBoolean("faithful_items", false);
    public final ValueBoolean actor = new ValueBoolean("actor", false);
    public final ValueBoolean fp = new ValueBoolean("fp", false);
    public final ValueBoolean relative = new ValueBoolean("relative", false);
    public final ValuePoint relativeOffset = new ValuePoint("relativeOffset", new Point(0, 0, 0));

    public final ValueBoolean axesPreview = new ValueBoolean("axes_preview", false);
    public final ValueString axesPreviewBone = new ValueString("axes_preview_bone", "");
    private long actionRevision;
    private long indexedActions = -1L;
    private final Map<Integer, List<Clip>> pointActions = new HashMap<>();
    private final List<Clip> rangedActions = new ArrayList<>();
    private final HandBobbingTimeline handBobbing = new HandBobbingTimeline();

    public Replay(String id)
    {
        super(id);

        this.add(this.stableId);
        this.add(this.form);
        this.add(this.keyframes);
        this.add(this.properties);
        this.add(this.pov);
        this.add(this.actions);

        this.add(this.enabled);
        this.add(this.category);
        this.add(this.label);
        this.add(this.nameTag);
        this.add(this.shadow);
        this.add(this.shadowSize);
        this.add(this.looping);

        this.add(this.faithfulInventory);
        this.add(this.faithfulItems);
        this.add(this.actor);
        this.add(this.fp);
        this.add(this.relative);
        this.add(this.relativeOffset);

        this.add(this.axesPreview);
        this.add(this.axesPreviewBone);
        this.actions.postCallback((value, flag) -> this.actionRevision++);
        this.keyframes.postCallback((value, flag) -> this.handBobbing.clear());
    }

    public long getActionRevision()
    {
        return this.actionRevision;
    }

    private List<Clip> getEventClips(int tick)
    {
        if (this.indexedActions != this.actionRevision)
        {
            this.pointActions.clear();
            this.rangedActions.clear();
            for (Clip clip : this.actions.get())
            {
                if (clip instanceof WorldItemActionClip)
                {
                    continue;
                }
                if (clip.duration.get() == 1 && !clip.isGlobal())
                {
                    this.pointActions.computeIfAbsent(clip.tick.get(), key -> new ArrayList<>()).add(clip);
                }
                else
                {
                    this.rangedActions.add(clip);
                }
            }
            this.indexedActions = this.actionRevision;
        }
        List<Clip> clips = new ArrayList<>(this.pointActions.getOrDefault(tick, List.of()));
        for (Clip clip : this.rangedActions)
        {
            if (clip.isGlobal() || clip.isInside(tick))
            {
                clips.add(clip);
            }
        }
        clips.sort(Comparator.comparingInt(clip -> clip.layer.get()));
        return clips;
    }

    public HandBobbingTimeline getHandBobbing()
    {
        return this.handBobbing;
    }

    /**
     * Normalizes a user-supplied category: trim, single segment (no {@code /}), empty = root.
     */
    public static String normalizeCategory(String raw)
    {
        if (raw == null)
        {
            return "";
        }

        String s = raw.trim();

        if (s.isEmpty())
        {
            return "";
        }

        int slash = s.indexOf('/');

        if (slash >= 0)
        {
            s = s.substring(0, slash).trim();
        }

        return s.isEmpty() ? "" : s;
    }

    public String getName()
    {
        String label = this.label.get();

        if (!label.isEmpty())
        {
            return label;
        }

        Form form = this.form.get();

        if (form == null)
        {
            return "-";
        }

        return form.getDisplayName();
    }

    /**
     * Camera-relative rendering is stub-only. Actor replays are physical
     * entities placed at absolute keyframe coordinates, so relative mode has
     * no effect while {@link #actor} is enabled.
     */
    public boolean isCameraRelative()
    {
        return this.relative.get() && !this.actor.get();
    }

    public void shift(float tick)
    {
        this.keyframes.shift(tick);
        this.properties.shift(tick);
        this.pov.shift(tick);
        this.actions.shift(tick);
    }

    public void applyActions(LivingEntity actor, SuperFakePlayer fakePlayer, Film film, int tick)
    {
        this.applyActions(actor, fakePlayer, film, tick, false);
    }

    public void applyActions(LivingEntity actor, SuperFakePlayer fakePlayer, Film film, int tick, boolean seeking)
    {
        this.applyActions(actor, fakePlayer, film, tick, seeking, false);
    }

    public void applyActions(LivingEntity actor, SuperFakePlayer fakePlayer, Film film, int tick, boolean seeking, boolean skipSeekActions)
    {
        tick = this.getTick(tick);
        List<Clip> clips = this.getEventClips(tick);

        if (!seeking)
        {
            fakePlayer.getRecordedSession().prepareInventory(this, actor, tick);
        }
        for (Clip clip : clips)
        {
            ActionClip action = (ActionClip) clip;
            if (action instanceof InventoryActionClip)
            {
                continue;
            }

            if (seeking ? action.canApplyOnSeek() : !skipSeekActions || !action.canApplyOnSeek())
            {
                action.apply(actor, fakePlayer, film, this, tick);
            }
        }
        if (!seeking)
        {
            for (Clip clip : clips)
            {
                if (clip instanceof InventoryActionClip inventory)
                {
                    inventory.apply(actor, fakePlayer, film, this, tick);
                }
            }
            fakePlayer.getRecordedSession().finishInventory(this, actor, tick);
        }
    }

    public void applyClientActions(int tick, IEntity entity, Film film)
    {
        tick = this.getTick(tick);

        SwipeActionClip.noteClientFilmTick(entity, tick);

        List<Clip> clips = this.getEventClips(tick);

        for (Clip clip : clips)
        {
            if (clip instanceof ActionClip actionClip && actionClip.isClient())
            {
                actionClip.applyClient(entity, film, this, tick);
            }
        }
    }

    public int getTick(int tick)
    {
        return this.looping.get() > 0 ? tick % this.looping.get() : tick;
    }
}
