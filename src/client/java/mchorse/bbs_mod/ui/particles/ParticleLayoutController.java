package mchorse.bbs_mod.ui.particles;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.Set;

/** Particle layout lock / reset / presets; geometry stays in {@link mchorse.bbs_mod.ui.dock.FilmDockLayout}. */
final class ParticleLayoutController
{
    private final UIParticleSchemePanel panel;
    private final ValueEditorLayout settings;
    private final UICopyPasteController presets;

    ParticleLayoutController(UIParticleSchemePanel panel)
    {
        this.panel = panel;
        this.settings = BBSSettings.editorLayoutSettings;
        this.presets = new UICopyPasteController(PresetManager.PARTICLE_LAYOUTS, "_CopyParticleLayout")
            .supplier(this::presetData)
            .consumer(this::applyPreset);
    }

    void fillLayoutMenu(ContextMenuManager menu)
    {
        menu.action(this.isLocked() ? Icons.LOCKED : Icons.UNLOCKED,
            this.isLocked() ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, this::toggleLock);
        menu.action(Icons.LAYOUT, UIKeys.FILM_LAYOUT_PRESETS, () ->
        {
            UIContext context = this.panel.getContext();
            this.presets.openPresets(context, context.mouseX, context.mouseY);
        });
        menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, this::reset);
    }

    boolean isLocked()
    {
        return !this.settings.isDockUnlocked(ValueEditorLayout.PARTICLE);
    }

    void toggleLock()
    {
        this.settings.setDockUnlocked(ValueEditorLayout.PARTICLE, this.isLocked());
        this.refresh();
    }

    void reset()
    {
        this.panel.dock.pushLayoutUndoSnapshot();
        this.settings.setHiddenPanels(ValueEditorLayout.PARTICLE, Set.of());
        this.settings.setLayout(ValueEditorLayout.PARTICLE, EditorLayoutNode.defaultParticleLayout());
        this.refresh();
    }

    EditorLayoutNode ensurePanels(EditorLayoutNode root)
    {
        return ParticleDockRequiredPanels.ensure(root, this.settings.getHiddenPanels(ValueEditorLayout.PARTICLE));
    }

    private MapType presetData()
    {
        MapType data = new MapType();

        data.put("particle_layout", this.settings
            .getOrCreateLayout(ValueEditorLayout.PARTICLE, EditorLayoutNode::defaultParticleLayout)
            .toData());

        return data;
    }

    private void applyPreset(MapType data, int mouseX, int mouseY)
    {
        BaseType layoutData = data.get("particle_layout");

        if (layoutData == null)
        {
            return;
        }

        EditorLayoutNode root = EditorLayoutNode.fromData(layoutData);

        if (root == null)
        {
            return;
        }

        this.panel.dock.pushLayoutUndoSnapshot();
        this.settings.setLayout(ValueEditorLayout.PARTICLE, this.ensurePanels(root));
        this.refresh();
    }

    private void refresh()
    {
        this.panel.dock.clearPanelDragState();
        this.panel.dock.setup(false);
        this.panel.requestDockResize();
    }
}
