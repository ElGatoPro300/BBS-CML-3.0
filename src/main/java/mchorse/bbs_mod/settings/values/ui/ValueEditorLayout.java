package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Dockable layout trees, keyed by layout id, plus a few editor sizes that predate them.
 *
 * <p>Ids are opaque to this class: an editor decides what it stores and under which name, so adding
 * one is a call site rather than another field with its own pair of accessors here. Whether two
 * editors share a tree or keep their own is likewise the editor's policy &mdash; this only records
 * which ids were marked as having their own, via {@link #setBound}.
 */
public class ValueEditorLayout extends BaseValue
{
    /** Bumped when the stored shape changes; older data is migrated on read. */
    private static final int VERSION = 1;

    /** Layout ids the film editor stores under. */
    public static final String FILM = "film";
    public static final String FILM_CAMERA = "film.camera";
    public static final String FILM_REPLAY = "film.replay";
    public static final String PARTICLE = "particle";

    private final Map<String, EditorLayoutNode> layouts = new LinkedHashMap<>();
    private final Set<String> bound = new HashSet<>();
    /** Panels the user hid, per layout id; hidden ids are not re-added by the dock's ensure pass. */
    private final Map<String, Set<String>> hiddenByLayout = new LinkedHashMap<>();
    /** Docks left in layout-editing mode, so unlock survives a restart. */
    private final Set<String> unlockedDocks = new HashSet<>();
    /* The film dock starts unlocked, so it is the lock that has to be remembered */
    private boolean filmDockLocked;
    /** Modifier timeline tracks shown in expanded (per-param) mode, by instance id. */
    private final Set<String> expandedModifierTracks = new HashSet<>();
    /**
     * Explicit fold overrides for modifier dope groups / companion subgroups.
     * Key = instance id, or {@code instanceId/masks|limbs}. Absent → caller default.
     */
    private final Map<String, Boolean> modifierTrackFolds = new LinkedHashMap<>();
    /**
     * What a kind of track is folded to by default, set by a layout preset: by role (the id of a modifier type, with a suffix for one of its
     * subgroups, or a folder name), so it holds in any film. An explicit fold of an instance wins over it.
     */
    private final Map<String, Boolean> foldRoles = new LinkedHashMap<>();
    /** The same for the groups of tracks of the replay editor, by group id. */
    private final Map<String, Boolean> trackGroupRoles = new LinkedHashMap<>();
    /** Where a panel sat before it was taken out of a layout, keyed by {@code layoutId/panelId}. */
    private final Map<String, PanelPlacement> placements = new LinkedHashMap<>();
    /** The windows of the detached panels of the film editor, by panel id. */
    private final Map<String, DetachedWindowPlacement> windows = new LinkedHashMap<>();

    private float stateEditorSizeH = 0.7F;
    private float stateEditorSizeV = 0.25F;
    private int keyframeLabelWidth = 120;
    private int cameraKeyframeLabelWidth = 140;

    /**
     * Sidebar splitter positions keyed by splitter id (see {@code UISplitter}). The unit is the
     * splitter's own &mdash; a fraction of its parent or pixels &mdash; so this stores floats and
     * leaves the meaning, and the clamping, to the owner.
     */
    private final Map<String, Float> splitSizes = new LinkedHashMap<>();
    private final Map<String, Boolean> sectionStates = new LinkedHashMap<>();

    public ValueEditorLayout(String id)
    {
        super(id);
    }

    /* Layout trees */

        private final List<EditorLayoutNode.SplitterNode> filmSplitters = new ArrayList<>();

    public EditorLayoutNode getFilmLayoutRoot()
    {
        return this.getOrCreateLayout(FILM, EditorLayoutNode::defaultFilmLayout);
    }

    public void setFilmLayoutRoot(EditorLayoutNode root)
    {
        this.setLayout(FILM, root);
        this.filmSplitters.clear();
        EditorLayoutNode.collectSplitters(this.getFilmLayoutRoot(), this.filmSplitters);
    }

    public List<EditorLayoutNode.SplitterNode> getFilmSplitters()
    {
        if (this.filmSplitters.isEmpty())
        {
            EditorLayoutNode.collectSplitters(this.getFilmLayoutRoot(), this.filmSplitters);
        }

        return this.filmSplitters;
    }

    public void setFilmSplitterRatio(int index, float ratio)
    {
        List<EditorLayoutNode.SplitterNode> splitters = this.getFilmSplitters();

        if (index >= 0 && index < splitters.size())
        {
            splitters.get(index).setRatio(MathUtils.clamp(ratio, EditorLayoutNode.MIN_RATIO, EditorLayoutNode.MAX_RATIO));
        }
    }

    public EditorLayoutNode getLayout(String id, Supplier<EditorLayoutNode> defaultSupplier)
    {
        EditorLayoutNode root = this.layouts.get(id);

        return root == null ? defaultSupplier.get() : root;
    }

    /**
     * Like {@link #getLayout} but seeds {@code layouts} so callers keep a stable tree identity
     * (needed for in-place splitter ratio edits during drag).
     */
    public EditorLayoutNode getOrCreateLayout(String id, Supplier<EditorLayoutNode> defaultSupplier)
    {
        EditorLayoutNode root = this.layouts.get(id);

        if (root == null)
        {
            root = defaultSupplier.get();
            this.setLayout(id, root);
        }

        return root;
    }

    public void setLayout(String id, EditorLayoutNode root)
    {
        BaseValue.edit(this, (v) ->
        {
            if (root == null)
            {
                this.layouts.remove(id);
            }
            else
            {
                this.layouts.put(id, root);
            }
        });
    }

    /** Whether this id keeps a layout of its own instead of sharing another one. */
    public boolean isBound(String id)
    {
        return this.bound.contains(id);
    }

    /**
     * Marks an id as keeping its own layout, seeding it from {@code seed} so binding starts from
     * what was on screen. Unbinding discards the copy.
     */
    public void setBound(String id, boolean isBound, EditorLayoutNode seed)
    {
        BaseValue.edit(this, (v) ->
        {
            if (isBound)
            {
                this.bound.add(id);

                if (!this.layouts.containsKey(id) && seed != null)
                {
                    this.layouts.put(id, seed);
                }
            }
            else
            {
                this.bound.remove(id);
                this.layouts.remove(id);
            }
        });
    }

    public Set<String> getHiddenPanels(String id)
    {
        Set<String> hidden = this.hiddenByLayout.get(id);

        return hidden == null ? new HashSet<>() : new HashSet<>(hidden);
    }

    public void setHiddenPanels(String id, Set<String> hidden)
    {
        BaseValue.edit(this, (v) ->
        {
            if (hidden == null || hidden.isEmpty())
            {
                this.hiddenByLayout.remove(id);
            }
            else
            {
                this.hiddenByLayout.put(id, new HashSet<>(hidden));
            }
        });
    }

    public boolean isDockUnlocked(String dockId)
    {
        return FILM.equals(dockId) ? !this.filmDockLocked : this.unlockedDocks.contains(dockId);
    }

    public void setDockUnlocked(String dockId, boolean unlocked)
    {
        BaseValue.edit(this, (v) ->
        {
            if (FILM.equals(dockId))
            {
                this.filmDockLocked = !unlocked;
            }
            else if (unlocked)
            {
                this.unlockedDocks.add(dockId);
            }
            else
            {
                this.unlockedDocks.remove(dockId);
            }
        });
    }

    public boolean isModifierTrackExpanded(String instanceId)
    {
        return instanceId != null && this.expandedModifierTracks.contains(instanceId);
    }

    public void setModifierTrackExpanded(String instanceId, boolean expanded)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        boolean currently = this.expandedModifierTracks.contains(instanceId);

        if (currently == expanded)
        {
            return;
        }

        BaseValue.edit(this, (v) ->
        {
            if (expanded)
            {
                this.expandedModifierTracks.add(instanceId);
            }
            else
            {
                this.expandedModifierTracks.remove(instanceId);
            }
        });
    }

    /**
     * Whether a modifier track group / companion subgroup is folded.
     * Missing keys use {@code defaultFolded} (main group default expanded,
     * Masks/Limbs default folded).
     */
    public boolean isModifierTrackFolded(String foldKey, boolean defaultFolded)
    {
        if (foldKey == null || foldKey.isEmpty())
        {
            return defaultFolded;
        }

        Boolean stored = this.modifierTrackFolds.get(foldKey);

        return stored == null ? defaultFolded : stored.booleanValue();
    }

    /**
     * Like {@link #isModifierTrackFolded(String, boolean)} with the default a layout preset gave to the role of the track before the
     * default of the code: an explicit fold, then the role, then {@code defaultFolded}.
     */
    public boolean isModifierTrackFolded(String foldKey, String role, boolean defaultFolded)
    {
        Boolean stored = foldKey == null || foldKey.isEmpty() ? null : this.modifierTrackFolds.get(foldKey);

        if (stored != null)
        {
            return stored.booleanValue();
        }

        Boolean preset = role == null || role.isEmpty() ? null : this.foldRoles.get(role);

        return preset == null ? defaultFolded : preset.booleanValue();
    }

    /** The folds the user has made, by key (a copy). */
    public Map<String, Boolean> getModifierTrackFolds()
    {
        return new LinkedHashMap<>(this.modifierTrackFolds);
    }

    /** Forgets the explicit folds of these keys as one change, so the role (or the default) decides again. */
    public void removeModifierTrackFolds(Collection<String> keys)
    {
        if (keys == null || keys.isEmpty() || !this.modifierTrackFolds.keySet().containsAll(keys))
        {
            return;
        }

        BaseValue.edit(this, (v) -> this.modifierTrackFolds.keySet().removeAll(keys));
    }

    public Map<String, Boolean> getFoldRoles()
    {
        return new LinkedHashMap<>(this.foldRoles);
    }

    public Map<String, Boolean> getTrackGroupRoles()
    {
        return new LinkedHashMap<>(this.trackGroupRoles);
    }

    /** Replaces what the kinds of tracks fold to by default, as one change. */
    public void setFoldRoles(Map<String, Boolean> modifiers, Map<String, Boolean> groups)
    {
        BaseValue.edit(this, (v) ->
        {
            this.foldRoles.clear();
            this.foldRoles.putAll(modifiers);
            this.trackGroupRoles.clear();
            this.trackGroupRoles.putAll(groups);
        });
    }

    /** Keeps what a group of tracks was folded to, for the replays that have no fold of their own yet. */
    public void setTrackGroupFolded(String groupId, boolean folded)
    {
        Boolean currently = this.trackGroupRoles.get(groupId);

        if (currently != null && currently.booleanValue() == folded)
        {
            return;
        }

        BaseValue.edit(this, (v) -> this.trackGroupRoles.put(groupId, folded));
    }

    public void setModifierTrackFolded(String foldKey, boolean folded)
    {
        if (foldKey == null || foldKey.isEmpty())
        {
            return;
        }

        Boolean currently = this.modifierTrackFolds.get(foldKey);

        if (currently != null && currently.booleanValue() == folded)
        {
            return;
        }

        BaseValue.edit(this, (v) -> this.modifierTrackFolds.put(foldKey, folded));
    }

    /** The folds kept for a modifier: its own and the ones of its subgroups ({@code id} and {@code id/...}). */
    public Map<String, Boolean> getModifierTrackFoldsOf(String instanceId)
    {
        Map<String, Boolean> folds = new LinkedHashMap<>();

        if (instanceId == null || instanceId.isEmpty())
        {
            return folds;
        }

        for (Map.Entry<String, Boolean> entry : this.modifierTrackFolds.entrySet())
        {
            if (entry.getKey().equals(instanceId) || entry.getKey().startsWith(instanceId + "/"))
            {
                folds.put(entry.getKey(), entry.getValue());
            }
        }

        return folds;
    }

    /** Sets several folds as one change. */
    public void setModifierTrackFolds(Map<String, Boolean> folds)
    {
        if (folds == null || folds.isEmpty())
        {
            return;
        }

        BaseValue.edit(this, (v) -> this.modifierTrackFolds.putAll(folds));
    }

    private static MapType rolesData(Map<String, Boolean> roles)
    {
        MapType data = new MapType();

        for (Map.Entry<String, Boolean> entry : roles.entrySet())
        {
            data.putBool(entry.getKey(), entry.getValue().booleanValue());
        }

        return data;
    }

    private static void readRoles(MapType data, Map<String, Boolean> roles)
    {
        for (String key : data.keys())
        {
            roles.put(key, data.getBool(key));
        }
    }

    /* Editor sizes that are not layout trees, kept here because they ship in the same settings key */

    public void setStateEditorSizeH(float stateEditorSizeH)
    {
        BaseValue.edit(this, (v) -> this.stateEditorSizeH = stateEditorSizeH);
    }

    public void setStateEditorSizeV(float stateEditorSizeV)
    {
        BaseValue.edit(this, (v) -> this.stateEditorSizeV = stateEditorSizeV);
    }

    public float getStateEditorSizeH()
    {
        return MathUtils.clamp(this.stateEditorSizeH, 0.1F, 0.9F);
    }

    public float getStateEditorSizeV()
    {
        return MathUtils.clamp(this.stateEditorSizeV, 0.1F, 0.9F);
    }

    public int getKeyframeLabelWidth()
    {
        return MathUtils.clamp(this.keyframeLabelWidth, 40, 400);
    }

    public void setKeyframeLabelWidth(int keyframeLabelWidth)
    {
        BaseValue.edit(this, (v) -> this.keyframeLabelWidth = MathUtils.clamp(keyframeLabelWidth, 40, 400));
    }

    public int getCameraKeyframeLabelWidth()
    {
        return MathUtils.clamp(this.cameraKeyframeLabelWidth, 40, 400);
    }

    public void setCameraKeyframeLabelWidth(int cameraKeyframeLabelWidth)
    {
        BaseValue.edit(this, (v) -> this.cameraKeyframeLabelWidth = MathUtils.clamp(cameraKeyframeLabelWidth, 40, 400));
    }

    /* Remembered placements */

    /** Where {@code panelId} sat in layout {@code id} before it was removed, or {@code null}. */
    public PanelPlacement getPlacement(String id, String panelId)
    {
        return this.placements.get(id + "/" + panelId);
    }

    /** Remembers (or, with {@code null}, forgets) where {@code panelId} sat in layout {@code id}. */
    public void setPlacement(String id, String panelId, PanelPlacement placement)
    {
        BaseValue.edit(this, (v) ->
        {
            if (placement == null)
            {
                this.placements.remove(id + "/" + panelId);
            }
            else
            {
                this.placements.put(id + "/" + panelId, placement);
            }
        });
    }

    /* Detached windows */

    /** The window placements by panel id (a copy). */
    public Map<String, DetachedWindowPlacement> getWindows()
    {
        return new LinkedHashMap<>(this.windows);
    }

    public DetachedWindowPlacement getWindow(String panelId)
    {
        return this.windows.get(panelId);
    }

    public void setWindow(String panelId, DetachedWindowPlacement placement)
    {
        if (!placement.equals(this.windows.get(panelId)))
        {
            BaseValue.edit(this, (v) -> this.windows.put(panelId, placement));
        }
    }

    /* Splitter sizes */

    public float getSplitSize(String key, float defaultValue)
    {
        Float size = this.splitSizes.get(key);

        return size == null ? defaultValue : size;
    }

    public void setSplitSize(String key, float value)
    {
        BaseValue.edit(this, (v) -> this.splitSizes.put(key, value));
    }

    /* Serialization */

    public boolean getSectionExpanded(String id, boolean defaultValue)
    {
        return this.sectionStates.getOrDefault(id, defaultValue);
    }

    public void setSectionExpanded(String id, boolean expanded)
    {
        if (!Boolean.valueOf(expanded).equals(this.sectionStates.get(id)))
        {
            BaseValue.edit(this, value -> this.sectionStates.put(id, expanded));
        }
    }

    @Override
    public BaseType toData()
    {
        MapType data = new MapType();
        MapType sections = new MapType();

        for (Map.Entry<String, Boolean> entry : this.sectionStates.entrySet())
        {
            sections.putBool(entry.getKey(), entry.getValue());
        }

        if (!sections.isEmpty())
        {
            data.put("sections", sections);
        }
        MapType layouts = new MapType();
        ListType bound = new ListType();

        for (Map.Entry<String, EditorLayoutNode> entry : this.layouts.entrySet())
        {
            layouts.put(entry.getKey(), entry.getValue().toData());
        }

        for (String id : this.bound)
        {
            bound.addString(id);
        }

        data.putInt("version", VERSION);
        data.put("layouts", layouts);

        if (!bound.isEmpty())
        {
            data.put("bound", bound);
        }

        MapType hidden = new MapType();

        for (Map.Entry<String, Set<String>> entry : this.hiddenByLayout.entrySet())
        {
            ListType ids = new ListType();

            for (String id : entry.getValue())
            {
                ids.addString(id);
            }

            hidden.put(entry.getKey(), ids);
        }

        if (!hidden.isEmpty())
        {
            data.put("hidden", hidden);
        }

        ListType unlocked = new ListType();

        for (String id : this.unlockedDocks)
        {
            unlocked.addString(id);
        }

        if (!unlocked.isEmpty())
        {
            data.put("unlocked_docks", unlocked);
        }

        if (this.filmDockLocked)
        {
            data.putBool("film_dock_locked", true);
        }

        ListType expandedTracks = new ListType();

        for (String id : this.expandedModifierTracks)
        {
            expandedTracks.addString(id);
        }

        if (!expandedTracks.isEmpty())
        {
            data.put("expanded_modifier_tracks", expandedTracks);
        }

        MapType folds = new MapType();

        for (Map.Entry<String, Boolean> entry : this.modifierTrackFolds.entrySet())
        {
            if (entry.getKey() != null && entry.getValue() != null)
            {
                folds.putBool(entry.getKey(), entry.getValue().booleanValue());
            }
        }

        if (!folds.isEmpty())
        {
            data.put("modifier_track_folds", folds);
        }

        if (!this.foldRoles.isEmpty())
        {
            data.put("fold_roles", rolesData(this.foldRoles));
        }

        if (!this.trackGroupRoles.isEmpty())
        {
            data.put("track_group_roles", rolesData(this.trackGroupRoles));
        }

        MapType placements = new MapType();

        for (Map.Entry<String, PanelPlacement> entry : this.placements.entrySet())
        {
            placements.put(entry.getKey(), entry.getValue().toData());
        }

        if (!placements.isEmpty())
        {
            data.put("placements", placements);
        }

        MapType windows = new MapType();

        for (Map.Entry<String, DetachedWindowPlacement> entry : this.windows.entrySet())
        {
            windows.put(entry.getKey(), entry.getValue().toData());
        }

        if (!windows.isEmpty())
        {
            data.put("windows", windows);
        }

        data.putFloat("state_editor_size_h", this.stateEditorSizeH);
        data.putFloat("state_editor_size_v", this.stateEditorSizeV);
        data.putInt("keyframe_label_width", this.keyframeLabelWidth);
        data.putInt("camera_keyframe_label_width", this.cameraKeyframeLabelWidth);

        MapType splits = new MapType();

        for (Map.Entry<String, Float> entry : this.splitSizes.entrySet())
        {
            splits.putFloat(entry.getKey(), entry.getValue());
        }

        if (!splits.isEmpty())
        {
            data.put("splits", splits);
        }

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.layouts.clear();
        this.bound.clear();
        this.hiddenByLayout.clear();
        this.unlockedDocks.clear();
        this.filmDockLocked = false;
        this.expandedModifierTracks.clear();
        this.modifierTrackFolds.clear();
        this.foldRoles.clear();
        this.trackGroupRoles.clear();
        this.placements.clear();
        this.windows.clear();
        this.splitSizes.clear();
        this.sectionStates.clear();

        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();
        MapType sections = map.getMap("sections");

        for (String id : sections.keys())
        {
            if (BaseType.isNumeric(sections.get(id)))
            {
                this.sectionStates.put(id, sections.getBool(id));
            }
        }

        if (map.has("layouts"))
        {
            MapType layouts = map.getMap("layouts");

            for (String id : layouts.keys())
            {
                EditorLayoutNode root = EditorLayoutNode.fromData(layouts.get(id));

                if (root != null)
                {
                    this.layouts.put(id, root);
                }
            }

            for (BaseType id : map.getList("bound"))
            {
                if (id != null && id.isString())
                {
                    this.bound.add(id.asString());
                }
            }
        }
        else
        {
            this.readLegacyLayouts(map);
        }

        MapType hiddenMap = map.getMap("hidden");

        for (String id : hiddenMap.keys())
        {
            Set<String> ids = new HashSet<>();

            for (BaseType panelId : hiddenMap.getList(id))
            {
                if (panelId != null && panelId.isString())
                {
                    ids.add(panelId.asString());
                }
            }

            if (!ids.isEmpty())
            {
                this.hiddenByLayout.put(id, ids);
            }
        }

        this.filmDockLocked = map.getBool("film_dock_locked");

        for (BaseType id : map.getList("unlocked_docks"))
        {
            if (id != null && id.isString())
            {
                this.unlockedDocks.add(id.asString());
            }
        }

        for (BaseType id : map.getList("expanded_modifier_tracks"))
        {
            if (id != null && id.isString())
            {
                this.expandedModifierTracks.add(id.asString());
            }
        }

        MapType folds = map.getMap("modifier_track_folds");

        for (String key : folds.keys())
        {
            this.modifierTrackFolds.put(key, folds.getBool(key));
        }

        readRoles(map.getMap("fold_roles"), this.foldRoles);
        readRoles(map.getMap("track_group_roles"), this.trackGroupRoles);

        MapType placementMap = map.getMap("placements");

        for (String key : placementMap.keys())
        {
            PanelPlacement placement = PanelPlacement.fromData(placementMap.get(key));

            if (placement != null)
            {
                this.placements.put(key, placement);
            }
        }

        MapType windowMap = map.getMap("windows");

        for (String key : windowMap.keys())
        {
            DetachedWindowPlacement placement = DetachedWindowPlacement.fromData(windowMap.get(key));

            if (placement != null)
            {
                this.windows.put(key, placement);
            }
        }

        this.stateEditorSizeH = map.getFloat("state_editor_size_h", 0.7F);
        this.stateEditorSizeV = map.getFloat("state_editor_size_v", 0.25F);
        this.keyframeLabelWidth = map.getInt("keyframe_label_width", 120);
        this.cameraKeyframeLabelWidth = map.getInt("camera_keyframe_label_width", this.keyframeLabelWidth);

        MapType splits = map.getMap("splits");

        for (String key : splits.keys())
        {
            BaseType size = splits.get(key);

            if (BaseType.isNumeric(size))
            {
                this.splitSizes.put(key, size.asNumeric().floatValue());
            }
        }
    }

    /** Reads the pre-{@link #VERSION} shape: one field per editor, plus the ratios that came before. */
    private void readLegacyLayouts(MapType map)
    {
        EditorLayoutNode particle = EditorLayoutNode.fromData(map.get("particle_layout"));

        if (particle != null)
        {
            this.layouts.put(PARTICLE, particle);
        }

        EditorLayoutNode film = EditorLayoutNode.fromData(map.get("film_layout"));

        if (film == null && (map.has("main_size_v") || map.has("editor_size_v")))
        {
            film = migrateLegacyFilmRatios(map.getFloat("main_size_v", 0.66F), map.getFloat("editor_size_v", 0.5F));
        }

        if (film != null)
        {
            this.layouts.put(FILM, film);
        }

        MapType editorLayouts = map.getMap("film_editor_layouts");
        MapType bindings = map.getMap("film_editor_layout_bindings");

        this.readLegacyFilmEditor(editorLayouts, bindings, "camera", FILM_CAMERA);
        this.readLegacyFilmEditor(editorLayouts, bindings, "replay", FILM_REPLAY);
    }

    private void readLegacyFilmEditor(MapType layouts, MapType bindings, String legacyId, String id)
    {
        EditorLayoutNode root = EditorLayoutNode.fromData(layouts.get(legacyId));

        if (root != null)
        {
            this.layouts.put(id, root);
        }

        if (bindings.getBool(legacyId))
        {
            this.bound.add(id);
        }
    }

    /**
     * Settings saved before the layout tree existed only knew two ratios: the main vertical split
     * and the one below it. Rebuild the default tree with those two applied.
     */
    private static EditorLayoutNode migrateLegacyFilmRatios(float mainRatio, float smallRatio)
    {
        EditorLayoutNode root = EditorLayoutNode.defaultFilmLayout();

        if (!(root instanceof EditorLayoutNode.SplitterNode))
        {
            return root;
        }

        EditorLayoutNode.SplitterNode splitter = (EditorLayoutNode.SplitterNode) root;
        Map<EditorLayoutNode.SplitterNode, Float> ratios = new HashMap<>();

        ratios.put(splitter, mainRatio);

        if (splitter.getSecond() instanceof EditorLayoutNode.SplitterNode)
        {
            ratios.put((EditorLayoutNode.SplitterNode) splitter.getSecond(), smallRatio);
        }

        return EditorLayoutNode.copyWithSplitterRatios(root, ratios);
    }
}
