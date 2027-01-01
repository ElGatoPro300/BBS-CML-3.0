package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelBoneReferences;
import mchorse.bbs_mod.models.editor.ModelGeometryClipboard;
import mchorse.bbs_mod.models.editor.ModelGeometryCommands;
import mchorse.bbs_mod.models.editor.ModelGeometryDocument;
import mchorse.bbs_mod.models.editor.ModelGeometryHierarchy;
import mchorse.bbs_mod.models.editor.ModelGeometryMirror;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Coordinates document sessions, tree selection and geometry widgets. */
final class UIModelGeometryEditor
{
    final UIModelGeometryTree tree = new UIModelGeometryTree(this);
    final UIScrollView properties = UI.scrollView(4, 5);
    final UIModelGeometryUV uv = new UIModelGeometryUV(this);
    final UIScrollView uvProperties = UI.scrollView(4, 5);
    final UIElement uvPanel = this.uv.createPanel(this.uvProperties);
    final UIModelGeometryViewport viewport = new UIModelGeometryViewport(this);
    final IModelSettingsHost panel;
    private final Map<String, Session> sessions = new HashMap<>();
    Session session;
    private final UITextbox search = new UITextbox(text -> this.refillLater());
    /** What was copied last, kept for the whole editor so it also goes into another model. */
    private static MapType clipboard;

    static final class Session
    {
        final ModelGeometryRepository repository;
        final ModelGeometryDocument document;
        final ModelGeometryCommands commands;
        final Set<String> hidden = new HashSet<>();
        final Set<String> locked = new HashSet<>();
        final Set<String> collapsed = new HashSet<>();
        MapType references;
        /** The names of the bones as the file has them. */
        private MapType savedNames;
        /** Whether it is not as the file, and the revision that is known of. */
        private boolean edited;
        private long checked;
        String bone = "";
        int cube = -1;

        Session(String id)
        {
            this.repository = new ModelGeometryRepository(id);
            this.document = this.repository.load(id);
            this.commands = new ModelGeometryCommands(this.document);
            this.references = this.document.names.toData().asMap();
            this.savedNames = this.references;
            this.checked = this.document.revision();
        }

        private boolean isEdited()
        {
            if (this.checked != this.document.revision())
            {
                this.checked = this.document.revision();
                this.edited = this.repository.isEdited(this.document);
            }

            return this.edited;
        }

        private void save()
        {
            this.repository.save(this.document);
            this.savedNames = this.document.names.toData().asMap();
            this.edited = false;
            this.checked = this.document.revision();
        }
    }

    UIModelGeometryEditor(IModelSettingsHost panel)
    {
        this.panel = panel;
        this.viewport.attach();
        this.tree.context(this::menu);
        this.search.placeholder(UIKeys.GENERAL_SEARCH).h(20);
    }

    /** Lets go of the geometry sessions of a model, or of every model in a folder, that moved or went away. */
    void forget(String path, boolean folder)
    {
        this.sessions.keySet().removeIf(id -> folder ? id.startsWith(path + "/") : id.equals(path));

        if (this.session != null && !this.sessions.containsValue(this.session))
        {
            this.session = null;
        }
    }

    boolean bind(String id)
    {
        this.viewport.stop();
        try
        {
            Session known = this.sessions.get(id);

            /* The other model editor can have written it */
            if (known != null && !known.isEdited() && known.repository.isOutdated())
            {
                this.forget(id, false);
            }

            this.session = id == null ? null : this.sessions.computeIfAbsent(id, Session::new);
            if (this.session != null && !this.session.document.groups().has(this.session.bone))
            {
                this.session.bone = this.session.document.groups().has("head") ? "head" : this.session.document.groups().keys().stream().findFirst().orElse("");
                this.session.cube = this.session.document.groups().getMap(this.session.bone).getList("cubes").isEmpty() ? -1 : 0;
            }
            this.refill();
            return this.session != null;
        }
        catch (RuntimeException e)
        {
            this.session = null;
            this.panel.getContext().notifyError(UIKeys.MODELS_GEOMETRY_UNSUPPORTED);
            return false;
        }
    }

    ModelGeometryDocument document()
    {
        return this.session == null ? null : this.session.document;
    }

    MapType element()
    {
        return this.session == null ? new MapType() : this.session.commands.element(this.session.bone, this.session.cube);
    }

    void select(String bone, int cube)
    {
        this.viewport.stop();
        this.session.bone = bone;
        this.session.cube = cube;
        this.refill();
    }

    boolean editable()
    {
        return this.session != null && !this.session.bone.isEmpty() && !this.session.locked.contains(this.session.bone);
    }

    void edited()
    {
        this.panel.preview().dirty();
        this.panel.geometryEdited();
    }

    /** Whether the geometry of a model has changes that are not in its file. */
    boolean isEdited(String id)
    {
        Session session = this.sessions.get(id);

        return session != null && session.isEdited();
    }

    /** What is read and written, for a message. */
    String getFile(String id)
    {
        Session session = this.sessions.get(id);

        return session == null ? id : session.repository.getFile();
    }

    void save(String id)
    {
        Session session = this.sessions.get(id);

        if (session != null)
        {
            session.save();
        }
    }

    /** Leaves the geometry of a model as its file has it, and the names of its bones in the settings too. */
    void discard(ModelSettings settings)
    {
        Session session = this.sessions.get(settings.getId());

        if (session != null)
        {
            rename(settings, session.references, session.savedNames);
            this.forget(settings.getId(), false);
        }
    }

    /**
     * Both maps have the names of the bones by the one each had when the file was read.
     *
     * @param from the names the settings have
     * @param to the ones they get
     */
    private static void rename(ModelSettings settings, MapType from, MapType to)
    {
        MapType config = settings.toData().asMap();
        boolean renamed = false;

        for (String original : to.keys())
        {
            if (!from.getString(original).equals(to.getString(original)))
            {
                config = ModelBoneReferences.rename(config, from.getString(original), to.getString(original));
                renamed = true;
            }
        }

        if (renamed)
        {
            settings.fromData(config);
        }
    }

    void history(boolean redo)
    {
        if (this.session != null && this.session.commands.history(redo))
        {
            this.refill();
        }
    }

    /** The tree is rebuilt once the text box is done with the key, since the box itself is part of what is rebuilt. */
    private void refillLater()
    {
        this.panel.getContext().defer(this::refill);
    }

    void refill()
    {
        boolean searching = this.search.isFocused();

        this.tree.cancel();
        this.tree.removeAll();
        this.properties.removeAll();
        this.uvProperties.removeAll();
        if (this.session == null)
        {
            return;
        }
        this.syncReferences();
        MapType groups = this.session.document.groups();
        if (!groups.has(this.session.bone))
        {
            this.session.bone = groups.keys().stream().findFirst().orElse("");
            this.session.cube = -1;
        }
        if (this.session.cube >= groups.getMap(this.session.bone).getList("cubes").size())
        {
            this.session.cube = -1;
        }
        UIIcon addBone = new UIIcon(Icons.FOLDER, b ->
        {
            this.session.bone = this.session.commands.addBone(this.session.bone);
            this.session.cube = -1;
            this.refill();
        });
        addBone.tooltip(UIKeys.MODELS_GEOMETRY_BONE);
        UIIcon addCube = new UIIcon(Icons.BLOCK, b ->
        {
            if (!this.editable())
            {
                return;
            }
            this.session.cube = this.session.commands.addCube(this.session.bone);
            this.refill();
        });
        addCube.tooltip(UIKeys.MODELS_GEOMETRY_CUBE.format(""));
        this.tree.add(UI.label(UIKeys.MODELS_GEOMETRY_HIERARCHY), UI.iconRow(addBone, addCube), this.search);
        this.tree.add(new UIModelGeometryTreeRow(this, "", -1, TreeGuides.Meta.ROOT, UIKeys.MODELS_GEOMETRY_ROOT));
        this.branch(groups, ModelGeometryHierarchy.order(this.document().source()), "", 0, 0);
        this.fillProperties();
        this.tree.resize();

        if (searching)
        {
            this.search.focus(this.panel.getContext());
        }

        this.properties.resize();
        this.uvProperties.resize();
        this.viewport.selectionChanged();
        this.edited();
    }

    private void syncReferences()
    {
        MapType names = this.session.document.names.toData().asMap();
        if (names.equals(this.session.references))
        {
            return;
        }
        ModelSettings settings = this.panel.settings();

        if (settings != null && settings.getId().equals(this.session.document.getId()))
        {
            rename(settings, this.session.references, names);
        }

        this.session.references = names;
    }

    private void branch(MapType groups, List<String> order, String parent, int depth, int lines)
    {
        String filter = this.search.getText().trim().toLowerCase();
        List<String> bones = order.stream()
            .filter(bone -> parent.equals(groups.getMap(bone).getString("parent")) && (filter.isEmpty() || this.matches(groups, bone, filter))).toList();
        for (int index = 0; index < bones.size(); index++)
        {
            String bone = bones.get(index);
            boolean last = index == bones.size() - 1;
            UIButton row = new UIModelGeometryTreeRow(this, bone, -1, new TreeGuides.Meta(depth, lines, last), IKey.constant(bone));
            row.context(this::menu);
            this.tree.add(row);
            if (this.session.collapsed.contains(bone))
            {
                continue;
            }
            int childLines = TreeGuides.childLines(lines, depth, last);
            boolean hasChildren = groups.keys().stream().anyMatch(key -> bone.equals(groups.getMap(key).getString("parent")));
            ListType cubes = groups.getMap(bone).getList("cubes");
            for (int i = 0; i < cubes.size(); i++)
            {
                UIButton child = new UIModelGeometryTreeRow(this, bone, i,
                    new TreeGuides.Meta(depth + 1, childLines, !hasChildren && i == cubes.size() - 1), UIKeys.MODELS_GEOMETRY_CUBE.format(i + 1));
                child.context(this::menu);
                this.tree.add(child);
            }
            this.branch(groups, order, bone, depth + 1, childLines);
        }
    }

    private void fillProperties()
    {
        if (this.session.bone.isEmpty())
        {
            return;
        }
        this.properties.add(UI.label(this.session.cube < 0 ? IKey.constant(this.session.bone) : UIKeys.MODELS_GEOMETRY_CUBE.format(this.session.cube + 1)));
        UIIcon visible = new UIIcon(Icons.VISIBLE, b ->
        {
            if (!this.session.hidden.remove(this.session.bone))
            {
                this.session.hidden.add(this.session.bone);
            }
            this.edited();
        });
        visible.tooltip(UIKeys.FORMS_EDITORS_GENERAL_VISIBLE);
        UIIcon lock = new UIIcon(() -> this.session.locked.contains(this.session.bone) ? Icons.LOCKED : Icons.UNLOCKED, b ->
        {
            if (!this.session.locked.remove(this.session.bone))
            {
                this.session.locked.add(this.session.bone);
            }
            this.refill();
        });
        lock.tooltip(UIKeys.FILM_LAYOUT_LOCK);
        this.properties.add(UI.iconRow(visible, lock));
        this.properties.add(new UIModelGeometryTransform(this));
        if (this.session.cube >= 0)
        {
            UITrackpad inflate = new UITrackpad(v -> this.edit(map -> map.putFloat("offset", v.floatValue())));
            inflate.setValue(this.element().getFloat("offset"));
            inflate.setEnabled(this.editable());
            this.properties.add(UI.label(UIKeys.MODELS_GEOMETRY_INFLATE), inflate);

            UIToggle mirror = new UIToggle(UIKeys.MODELS_GEOMETRY_CUBE_MIRROR, b -> this.edit(map -> ModelGeometryMirror.setBoxMirror(map, b.getValue())));

            mirror.setValue(ModelGeometryMirror.isBoxMirrored(this.element()));
            mirror.setEnabled(this.editable());
            this.properties.add(mirror);
        }
        this.uv.fillProperties(this.uvProperties);
    }

    void edit(Consumer<MapType> edit)
    {
        if (!this.editable())
        {
            return;
        }
        this.session.commands.edit(this.session.bone, this.session.cube, edit);
        this.viewport.selectionChanged();
        this.edited();
    }

    /** The ways to move the pivot of what is selected: a cube has a centre and a bottom, a bone only has its cubes to centre on. */
    private void pivotMenu(ContextMenuManager menu)
    {
        boolean cube = this.session.cube >= 0;

        menu.action(Icons.SPHERE, cube ? UIKeys.MODELS_GEOMETRY_PIVOT_CENTER : UIKeys.MODELS_GEOMETRY_PIVOT_CENTER_BONE, () -> this.movePivot(ModelGeometryCommands.Pivot.CENTER));

        if (cube)
        {
            menu.action(Icons.MOVE_TO, UIKeys.MODELS_GEOMETRY_PIVOT_BOTTOM, () -> this.movePivot(ModelGeometryCommands.Pivot.BOTTOM));
        }

        menu.action(Icons.REFRESH, UIKeys.MODELS_GEOMETRY_PIVOT_RESET, () -> this.movePivot(ModelGeometryCommands.Pivot.RESET));
    }

    private void movePivot(ModelGeometryCommands.Pivot pivot)
    {
        this.session.commands.pivot(this.session.bone, this.session.cube, pivot);
        this.refill();
    }

    /** Whether a bone, or one of the bones below it, has the text in its name. */
    private boolean matches(MapType groups, String bone, String filter)
    {
        if (bone.toLowerCase().contains(filter))
        {
            return true;
        }

        for (String key : groups.keys())
        {
            if (bone.equals(groups.getMap(key).getString("parent")) && this.matches(groups, key, filter))
            {
                return true;
            }
        }

        return false;
    }

    void menu(ContextMenuManager menu)
    {
        menu.action(Icons.SEARCH, UIKeys.MODELS_GEOMETRY_FOCUS, this.viewport::focus);

        if (!this.editable())
        {
            return;
        }

        menu.action(Icons.COPY, UIKeys.GENERAL_COPY, () -> clipboard = this.session.cube >= 0
            ? ModelGeometryClipboard.copyCube(this.document().source(), this.session.bone, this.session.cube)
            : ModelGeometryClipboard.copyBranch(this.document().source(), this.session.bone));

        if (clipboard != null)
        {
            menu.action(Icons.PASTE, UIKeys.GENERAL_PASTE, () ->
            {
                ModelGeometryHierarchy.Selection pasted = this.session.commands.paste(clipboard, this.session.bone, this.session.cube);

                if (pasted != null)
                {
                    this.session.bone = pasted.bone();
                    this.session.cube = pasted.cube();
                    this.refill();
                }
            });
        }

        menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, () ->
        {
            this.session.bone = this.session.commands.duplicate(this.session.bone, this.session.cube);
            if (this.session.cube >= 0)
            {
                this.session.cube = this.session.document.groups().getMap(this.session.bone).getList("cubes").size() - 1;
            }
            this.refill();
        });
        menu.action(Icons.HORIZONTAL_ARROW, UIKeys.MODELS_GEOMETRY_FLIP_X, () ->
        {
            this.session.commands.flip(this.session.bone, this.session.cube);
            this.refill();
        });
        menu.action(Icons.DUPE, UIKeys.MODELS_GEOMETRY_DUPE_MIRROR_X, () ->
        {
            ModelGeometryHierarchy.Selection copy = this.session.commands.duplicateMirrored(this.session.bone, this.session.cube);

            this.session.bone = copy.bone();
            this.session.cube = copy.cube();
            this.refill();
        });
        this.pivotMenu(menu);
        menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () ->
        {
            this.session.commands.remove(this.session.bone, this.session.cube);
            this.session.cube = -1;
            this.refill();
        });
        if (this.session.cube < 0)
        {
            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () ->
            {
                UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(UIKeys.GENERAL_RENAME, UIKeys.MODELS_GEOMETRY_BONE, name ->
                {
                    this.session.bone = this.session.commands.rename(this.session.bone, name);
                    this.refill();
                });
                prompt.text.setText(this.session.bone);
                UIOverlay.addOverlay(this.panel.getContext(), prompt);
            });
            menu.action(Icons.FOLDER, UIKeys.TRANSFORMS_SPACE_PARENT, () ->
            {
                UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.TRANSFORMS_SPACE_PARENT, null);
                String root = UIKeys.MODELS_GEOMETRY_ROOT.get();
                picker.addValues(Stream.concat(Stream.of(root), this.session.document.groups().keys().stream()).toList());
                picker.callback(values ->
                {
                    try
                    {
                        this.session.commands.parent(this.session.bone, root.equals(values.get(0)) ? "" : values.get(0));
                        picker.close();
                        this.refill();
                    }
                    catch (IllegalArgumentException e) { this.panel.getContext().notifyError(UIKeys.GENERAL_ERROR); }
                });
                UIOverlay.addOverlay(this.panel.getContext(), picker);
            });
        }
    }
}
