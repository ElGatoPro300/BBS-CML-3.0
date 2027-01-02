package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.nbt.WorldTimeTrack;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ColorMigration;
import mchorse.bbs_mod.modifiers.LimitRotationMigration;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.OutlineMigration;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.settings.values.ui.ValueTrackColors;
import mchorse.bbs_mod.settings.values.ui.ValueTrackTitles;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Replay extends ValueGroup
{
    public final ValueString stableId = new ValueString("stable_id", "");
    /**
     * Identity other parts of the film refer to this replay by (a colour mask measured from it): unlike the index it survives
     * reordering and deleting other replays. Empty until something refers to the replay, see {@link #ensureUid()}; the list actions
     * reset it on a copy. Not the {@link #stableId}, which is reserved for the collaboration addons.
     */
    public final ValueString uid = new ValueString("uid", "");
    public final ValueForm form = new ValueForm("form");
    public final ReplayKeyframes keyframes = new ReplayKeyframes("keyframes");
    public final FormProperties properties = new FormProperties("properties");
    public final ModifierKeyframeMaps modifierKeyframes = new ModifierKeyframeMaps("modifier_keyframes");
    /** Film-only modifier slots (timeline Add); does not grow {@link Form#modifiers}. */
    public final ModifierStack contextModifiers = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
    /** The folders of the film modifiers (the film side of the modifiers timeline); written only when not empty. */
    public final ModifierFolders contextFolders = new ModifierFolders(ModifiersConstants.CONTEXT_FOLDERS_ID);
    /** Local tracks of the variables timeline ({@code bbs.local.*} of this replay); written only when there are tracks. */
    public final VariableTracks localVariables = new VariableTracks("local_variables");
    public final ReplayPov pov = new ReplayPov("pov");
    public final Clips actions = new Clips("actions", BBSMod.getFactoryActionClips());

    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    /**
     * Single-level folder name for the replay list (empty = root). No {@code /} — see {@link #normalizeCategory(String)}.
     */
    public final ValueString category = new ValueString("category", "");
    /** Whether this replay is a group: a folder with a timeline of its own that acts on its members; it has no form. */
    public final ValueBoolean isGroup = new ValueBoolean("is_group", false);
    /** Custom ARGB color for a group header (0 = automatic color derived from the group name). */
    public final ValueInt groupColor = new ValueInt("group_color", 0);
    /** Whether the vanilla animations of the mob are written as pose keyframes while it is recorded (see the mob capture). */
    public final ValueBoolean vanillaMobPlayback = new ValueBoolean("vanilla_mob_playback", false);
    /** The groups this replay is in: their ids ({@link #uid}), outermost first, joined by {@code /}; empty at the root. */
    public final ValueString group = new ValueString("group", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueString nameTag = new ValueString("name_tag", "");
    public final ValueBoolean shadow = new ValueBoolean("shadow", true);
    public final ValueFloat shadowSize = new ValueFloat("shadow_size", 0.5F);
    /** The width of the shadow along Z; a replay saved before it existed keeps the shape it had, so it follows {@link #shadowSize}. */
    public final ValueFloat shadowSizeZ = new ValueFloat("shadow_size_z", 0.5F);
    public final ValueFloat shadowOpacity = new ValueFloat("shadow_opacity", 1F, 0F, 1F);
    public final ValueFloat shadowOffsetX = new ValueFloat("shadow_offset_x", 0F);
    public final ValueFloat shadowOffsetY = new ValueFloat("shadow_offset_y", 0F);
    public final ValueFloat shadowOffsetZ = new ValueFloat("shadow_offset_z", 0F);
    public final ValueInt looping = new ValueInt("looping", 0);

    public final ValueBoolean faithfulInventory = new ValueBoolean("faithful_inventory", false);
    public final ValueBoolean faithfulItems = new ValueBoolean("faithful_items", false);
    public final ValueBoolean actor = new ValueBoolean("actor", false);
    public final ValueBoolean fp = new ValueBoolean("fp", false);
    public final ValueBoolean relative = new ValueBoolean("relative", false);
    public final ValuePoint relativeOffset = new ValuePoint("relativeOffset", new Point(0, 0, 0));

    public final ValueBoolean axesPreview = new ValueBoolean("axes_preview", false);
    public final ValueString axesPreviewBone = new ValueString("axes_preview_bone", "");
    /** Ids of the pose tracks (a pose or a layer of overlay of a form) whose tracks list the bones the form hides, saved with the film. */
    public final ValueStringKeys shownHiddenBones = new ValueStringKeys("shown_hidden_bones");
    /** The NBT keys the capture leaves out of this replay's tracks: the list of the take, copied when it was made, and editable. */
    public final ValueStringKeys excludedNbtKeys = new ValueStringKeys("excluded_nbt_keys");
    /** The NBT and data tracks whose world time mark is the opposite of their default. */
    public final ValueStringKeys worldTimeTracks = new ValueStringKeys("world_time_tracks");
    /* The ids are the ones 2.2 saves, so its names and colors load */
    public final ValueTrackTitles trackTitles = new ValueTrackTitles("custom_sheet_titles");
    public final ValueTrackColors trackColors = new ValueTrackColors("sheet_colors");
    private long actionRevision;
    private long indexedActions = -1L;
    /** The clips the index was made from, and the tick and duration each had: an undo or a redo puts values back without telling the replay. */
    private final List<Clip> indexedClips = new ArrayList<>();
    private int[] indexedTimes = new int[0];
    private final Map<Integer, List<Clip>> pointActions = new HashMap<>();
    private final List<Clip> rangedActions = new ArrayList<>();
    private final HandBobbingTimeline handBobbing = new HandBobbingTimeline();

    @Override
    public void fromData(BaseType data)
    {
        this.localVariables.clearIfAbsent(data);
        this.contextFolders.clearIfAbsent(data);

        super.fromData(data);

        if (data instanceof MapType map && !map.has(this.shadowSizeZ.getId()))
        {
            this.shadowSizeZ.set(this.shadowSize.get());
        }

        /* Old tracks of properties that became modifiers */
        OutlineMigration.migrateTracks(this.form.get(), this.properties, this.modifierKeyframes);
        ColorMigration.migrateTracks(this.form.get(), this.properties, this.modifierKeyframes);
        LimitRotationMigration.migrateTracks(this.form.get(), this.properties, this.modifierKeyframes);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        /* Only a film that uses groups carries their fields */
        if ((value == this.isGroup || value == this.group || value == this.groupColor || value == this.category || value == this.vanillaMobPlayback)
            && ((BaseValueBasic<?>) value).isDefault())
        {
            return false;
        }

        return VariableTracks.persists(value) && ModifierFolders.persists(value) && super.canPersist(value);
    }

    /** The film this replay is in, or {@code null} when it is in none. */
    private Film getFilm()
    {
        return this.getParent() instanceof Replays replays && replays.getParent() instanceof Film film ? film : null;
    }

    /** Whether the numbers of the track say when something happened in the world (see {@link WorldTimeTrack}). */
    public boolean isWorldTime(String trackId)
    {
        return WorldTimeTrack.isByDefault(trackId) != this.worldTimeTracks.get().contains(trackId);
    }

    public void markWorldTime(String trackId)
    {
        if (!this.isWorldTime(trackId))
        {
            this.toggleWorldTime(trackId);
        }
    }

    public void toggleWorldTime(String trackId)
    {
        Set<String> marked = new HashSet<>(this.worldTimeTracks.get());

        if (!marked.remove(trackId))
        {
            marked.add(trackId);
        }

        this.worldTimeTracks.set(marked);
    }

    public Replay(String id)
    {
        super(id);

        this.add(this.stableId);
        this.add(this.uid);
        this.add(this.form);
        this.add(this.keyframes);
        this.add(this.properties);
        this.add(this.modifierKeyframes);
        this.add(this.contextModifiers);
        this.add(this.contextFolders);
        this.add(this.localVariables);
        this.add(this.localVariables.groups);
        this.add(this.pov);
        this.add(this.actions);

        /* The expressions of the modifier parameters read the local tracks of this replay and the global ones of its film */
        this.modifierKeyframes.setVariables(new HostVariables(() -> this.localVariables, this::getFilm)::lookup);

        this.add(this.enabled);
        this.add(this.category);
        this.add(this.isGroup);
        this.add(this.groupColor);
        this.add(this.vanillaMobPlayback);
        this.add(this.group);
        this.add(this.label);
        this.add(this.nameTag);
        this.add(this.shadow);
        this.add(this.shadowSize);
        this.add(this.shadowSizeZ);
        this.add(this.shadowOpacity);
        this.add(this.shadowOffsetX);
        this.add(this.shadowOffsetY);
        this.add(this.shadowOffsetZ);
        this.add(this.looping);

        this.add(this.faithfulInventory);
        this.add(this.faithfulItems);
        this.add(this.actor);
        this.add(this.fp);
        this.add(this.relative);
        this.add(this.relativeOffset);

        this.add(this.axesPreview);
        this.add(this.axesPreviewBone);
        this.add(this.shownHiddenBones);
        this.add(this.excludedNbtKeys);
        this.add(this.worldTimeTracks);
        this.add(this.trackTitles);
        this.add(this.trackColors);
        this.actions.postCallback((value, flag) -> this.actionRevision++);
        this.keyframes.postCallback((value, flag) -> this.handBobbing.clear());
    }

    /** @return the {@link #uid} of the replay, given one first when it has none */
    public String ensureUid()
    {
        if (this.uid.get().isEmpty())
        {
            this.uid.set(UUID.randomUUID().toString());
        }

        return this.uid.get();
    }

    /** Whether this group replay carries any animated keyframes on its property or shadow tracks. */
    public boolean hasGroupKeyframes()
    {
        if (!this.isGroup.get())
        {
            return false;
        }

        if (this.keyframes.hasShadowKeyframes())
        {
            return true;
        }

        for (BaseValue value : this.properties.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel && !channel.isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    public long getActionRevision()
    {
        return this.actionRevision;
    }

    /** Whether the clips that the index holds are still the clips of the actions, at the same time: they are not after an undo or a redo of an edit. */
    private boolean indexIsCurrent()
    {
        List<Clip> now = this.actions.get();

        if (now.size() != this.indexedClips.size())
        {
            return false;
        }

        for (int i = 0; i < now.size(); i++)
        {
            Clip clip = now.get(i);

            if (clip != this.indexedClips.get(i) || clip.tick.get() != this.indexedTimes[i * 2] || clip.duration.get() != this.indexedTimes[i * 2 + 1])
            {
                return false;
            }
        }

        return true;
    }

    private List<Clip> getEventClips(int tick)
    {
        if (this.indexedActions != this.actionRevision || !this.indexIsCurrent())
        {
            this.pointActions.clear();
            this.rangedActions.clear();
            this.indexedClips.clear();
            this.indexedClips.addAll(this.actions.get());
            this.indexedTimes = new int[this.indexedClips.size() * 2];

            for (int i = 0; i < this.indexedClips.size(); i++)
            {
                this.indexedTimes[i * 2] = this.indexedClips.get(i).tick.get();
                this.indexedTimes[i * 2 + 1] = this.indexedClips.get(i).duration.get();
            }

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

    public void applyClientActions(int tick, IEntity entity, Film film, boolean playing)
    {
        tick = this.getTick(tick);

        SwipeActionClip.noteClientFilmTick(entity, tick);
        SoundActionClip.noteClientFilmTick(entity, tick);

        List<Clip> clips = this.getEventClips(tick);

        SoundActionClip.releaseOutside(entity, clips);

        for (Clip clip : clips)
        {
            if (clip instanceof ActionClip actionClip && actionClip.isClient())
            {
                actionClip.applyClient(entity, film, this, tick, playing);
            }
        }
    }

    public int getTick(int tick)
    {
        return this.looping.get() > 0 ? tick % this.looping.get() : tick;
    }
}
