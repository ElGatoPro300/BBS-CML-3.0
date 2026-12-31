package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.effects.FocusMigration;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.groups.ReplayCategoryMigration;
import mchorse.bbs_mod.film.markers.FilmMarkers;
import mchorse.bbs_mod.film.replays.Inventory;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.film.world.WorldExportSettings;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.settings.values.ui.ValueCategoryColors;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.clips.Clips;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

public class Film extends ValueGroup
{
    public final Clips camera = new Clips("camera", BBSMod.getFactoryCameraClips());
    public final Replays replays = new Replays("replays");
    /**
     * Names of replay categories that exist even with no replay assigned (empty groups).
     * Union with {@link Replay#category} on each replay defines all categories in the UI.
     */
    public final ValueStringKeys replayCategoryNames = new ValueStringKeys("replay_categories");
    /**
     * Film-owned Clip-modifiers workspace stack (not on {@link Replay}). Bindings
     * reference camera clips by id — see modifiers-clip-workspace-blueprint.
     */
    public final ModifierStack clipModifiers = new ModifierStack(ModifiersConstants.CLIP_STACK_ID, ModifierStackKind.CLIP);
    public final ModifierKeyframeMaps clipModifierKeyframes = new ModifierKeyframeMaps(
        ModifiersConstants.CLIP_KEYFRAMES_ID
    );
    /** Global tracks of the variables timeline ({@code bbs.global.*}); written only when there are tracks. */
    public final VariableTracks globalVariables = new VariableTracks("global_variables");
    private final FilmLoudness loudness = new FilmLoudness(this, (link) -> BBSMod.getLoudness().get(link));
    public final ValueCategoryColors replayCategoryColors = new ValueCategoryColors("replay_category_colors");

    public final Inventory inventory = new Inventory("inventory");
    public final ValueFloat hp = new ValueFloat("hp", 20F);
    public final ValueFloat hunger = new ValueFloat("hunger", 20F);
    public final ValueInt xpLevel = new ValueInt("xp_level", 0);
    public final ValueFloat xpProgress = new ValueFloat("xp_progress", 0F);
    
    public final ValueString description = new ValueString("description", "");
    public final FilmResolution resolution = new FilmResolution();
    /* What the project export bakes of the world; off by default and not saved while untouched. */
    public final WorldExportSettings worldExport = new WorldExportSettings();
    /** Small PNG encoded as Base64, portable across repositories and document copies. */
    public final ValueString thumbnail = new ValueString("thumbnail", "");
    /** UTC instant as ISO-8601 ({@link Instant#toString()}), set when the film is first created. */
    public final ValueString createdAt = new ValueString("created_at", "");
    /** Time spent editing with recent input (excludes AFK idle in the film editor). */
    public final ValueLong timeSpentActive = new ValueLong("time_spent_active", 0L);
    public final ValueList<FilmContributor> contributors = new ValueList<>("contributors")
    {
        @Override
        protected FilmContributor create(String id)
        {
            return new FilmContributor(id);
        }
    };

    /** The places to look at the scene from that were saved. */
    public final ValueList<FilmView> views = new ValueList<>("views")
    {
        @Override
        protected FilmView create(String id)
        {
            return new FilmView(id);
        }
    };

    /** The notes on the timeline; written only when there are markers. */
    public final FilmMarkers markers = new FilmMarkers("markers");

    /** How loud its audio clips are. */
    public FilmLoudness getLoudness()
    {
        return this.loudness;
    }

    public Film()
    {
        super("");

        this.add(this.camera);
        this.add(this.replays);
        this.add(this.replayCategoryNames);
        this.add(this.clipModifiers);
        this.add(this.clipModifierKeyframes);
        this.add(this.globalVariables);
        this.add(this.globalVariables.groups);

        /* The expressions of the modifiers of the clips read the global tracks of this film (there is no host replay) */
        this.clipModifierKeyframes.setVariables(new HostVariables(() -> null, () -> this)::lookup);
        this.add(this.replayCategoryColors);

        this.add(this.inventory);
        this.add(this.hp);
        this.add(this.hunger);
        this.add(this.xpLevel);
        this.add(this.xpProgress);
        
        this.add(this.description);
        this.add(this.resolution);
        this.add(this.worldExport);
        this.add(this.thumbnail);
        this.add(this.createdAt);
        this.add(this.timeSpentActive);
        this.add(this.contributors);
        this.add(this.views);
        this.add(this.markers);
    }

    @Override
    public void fromData(BaseType data)
    {
        this.globalVariables.clearIfAbsent(data);
        this.markers.clearIfAbsent(data);

        super.fromData(data);

        ReplayCategoryMigration.migrate(this);
        FocusMigration.migrate(this.clipModifiers);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        if (value == this.markers && this.markers.getList().isEmpty())
        {
            return false;
        }

        return VariableTracks.persists(value) && (value != this.worldExport || this.worldExport.isCustomized()) && super.canPersist(value);
    }

    public void addWork(String uuid, String name, long ticks)
    {
        if (ticks <= 0L)
        {
            return;
        }
        this.timeSpentActive.set(this.timeSpentActive.get() + ticks);
        if (uuid == null || uuid.isEmpty())
        {
            return;
        }
        FilmContributor contributor = this.contributors.getList().stream()
            .filter(entry -> entry.uuid.get().equals(uuid)).findFirst().orElse(null);
        if (contributor == null)
        {
            contributor = new FilmContributor(Integer.toString(this.contributors.getList().size()));
            contributor.uuid.set(uuid);
            this.contributors.add(contributor);
        }
        contributor.name.set(name);
        contributor.ticks.set(contributor.ticks.get() + ticks);
    }

    public void stampCreationTimeNow()
    {
        this.createdAt.set(Instant.now().toString());
    }

    /**
     * @return Localized date/time for UI, or {@code null} if missing/legacy films without {@link #createdAt}.
     */
    public static String formatCreatedAtForDisplay(String isoUtc)
    {
        if (isoUtc == null || isoUtc.isEmpty())
        {
            return null;
        }

        try
        {
            return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                .withLocale(Locale.getDefault())
                .format(Instant.parse(isoUtc).atZone(ZoneId.systemDefault()));
        }
        catch (DateTimeException e)
        {
            return isoUtc;
        }
    }

    public Replay getFirstPersonReplay()
    {
        for (Replay replay : this.replays.getList())
        {
            if (replay.fp.get())
            {
                return replay;
            }
        }

        return null;
    }

    public boolean hasFirstPerson()
    {
        return this.getFirstPersonReplay() != null;
    }
}
