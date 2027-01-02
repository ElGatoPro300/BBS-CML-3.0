package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickLauncher;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarHost;
import mchorse.bbs_mod.ui.film.toolbar.sections.TimelineSections;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Film dock Modifiers timeline: workspace category bar + {@link UIModifiersTimelineView}.
 */
public class UIModifiersTimelinePanel extends UIElement
{
    public final UIModifiersTimelineView view;

    private final UIFilmPanel film;
    private final UIModifierWorkspaceCategoryBar categoryBar;
    private final TimelineToolbarHost toolbar;
    private ModifierFilmWorkspace workspace = ModifiersFeatures.isEnabled() ? ModifierFilmWorkspace.MODIFIERS : ModifierFilmWorkspace.CONSTRAINTS;

    public UIModifiersTimelinePanel(UIFilmPanel film)
    {
        this.film = film;
        this.view = new UIModifiersTimelineView(new FilmHost());
        this.toolbar = new TimelineToolbarHost(this, ValueTimelineToolbarDocks.MODIFIERS, TimelineSections.modifiers(film, this.view));

        UIElement content = this.toolbar.getContent();

        this.view.relative(content).full(content);
        this.categoryBar = new UIModifierWorkspaceCategoryBar(this::getWorkspace, this::setWorkspace);
        this.categoryBar.relative(content).x(0).y(0).w(UIKeyframes.LABEL_WIDTH_DEFAULT).h(20);
        content.add(this.view);
        content.add(this.categoryBar);
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }

    public ModifierFilmWorkspace getWorkspace()
    {
        return this.workspace;
    }

    public void setWorkspace(ModifierFilmWorkspace workspace)
    {
        if (workspace == null || workspace == this.workspace)
        {
            return;
        }

        this.workspace = workspace;
        this.view.forceResync();
    }

    /** After a family was turned on or off: its category comes or goes, and one that went is not left open. */
    public void syncFamilies()
    {
        this.categoryBar.rebuild();
        this.categoryBar.resize();

        if (!this.workspace.isEnabled())
        {
            this.setWorkspace(ModifiersFeatures.isEnabled() ? ModifierFilmWorkspace.MODIFIERS : ModifierFilmWorkspace.CONSTRAINTS);
        }
    }

    public void setPropertiesVisible(boolean visible)
    {
        this.view.setPropertiesVisible(visible);
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);
        /* Edit panels mount on shared film editArea — sync when the dock tab toggles. */
        this.view.setVisible(visible);
        this.categoryBar.setVisible(visible);
    }

    @Override
    public void resize()
    {
        if (this.categoryBar.isVisible())
        {
            int labelWidth = this.view.getLabelWidth();

            this.categoryBar.relative(this.toolbar.getContent()).x(0).y(0).w(labelWidth).h(20);
            this.categoryBar.resize();
        }

        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        this.toolbar.render(context, () -> UIModifiersTimelinePanel.super.render(context));
    }

    private class FilmHost implements ModifierTimelineHost
    {
        @Override
        public boolean isClipModifiersWorkspace()
        {
            return UIModifiersTimelinePanel.this.workspace == ModifierFilmWorkspace.CLIP;
        }

        @Override
        public ModifierFamily getFamily()
        {
            return UIModifiersTimelinePanel.this.workspace.family;
        }

        @Override
        public void showFamily(ModifierFamily family)
        {
            UIModifiersTimelinePanel.this.setWorkspace(ModifierFilmWorkspace.of(family));
        }

        @Override
        public Clips getCameraClips()
        {
            Film currentFilm = UIModifiersTimelinePanel.this.film.getData();

            return currentFilm == null ? null : currentFilm.camera;
        }

        @Override
        public Form getForm()
        {
            if (this.isClipModifiersWorkspace())
            {
                return null;
            }

            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.form.get();
        }

        @Override
        public ModifierKeyframeMaps getModifierKeyframes()
        {
            if (this.isClipModifiersWorkspace())
            {
                Film currentFilm = UIModifiersTimelinePanel.this.film.getData();

                return currentFilm == null ? null : currentFilm.clipModifierKeyframes;
            }

            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.modifierKeyframes;
        }

        @Override
        public ModifierStack getContextModifierStack()
        {
            if (this.isClipModifiersWorkspace())
            {
                Film currentFilm = UIModifiersTimelinePanel.this.film.getData();

                return currentFilm == null ? null : currentFilm.clipModifiers;
            }

            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.contextModifiers;
        }

        @Override
        public ModifierFolders getContextFolders()
        {
            if (this.isClipModifiersWorkspace())
            {
                return null;
            }

            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.contextFolders;
        }

        @Override
        public ModifierKeyframeContext getKeyframeContext()
        {
            return this.isClipModifiersWorkspace()
                ? ModifierKeyframeContext.FILM_CLIP
                : ModifierKeyframeContext.FILM_REPLAY;
        }

        @Override
        public Icon getContextOwnershipIcon()
        {
            return this.isClipModifiersWorkspace() ? Icons.CAMERA : Icons.FILM;
        }

        @Override
        public Supplier<Integer> getDuration()
        {
            return () ->
            {
                Film currentFilm = UIModifiersTimelinePanel.this.film.getData();

                return currentFilm == null ? 0 : currentFilm.camera.calculateDuration();
            };
        }

        @Override
        public Function<Consumer<Keyframe>, UIKeyframes> createKeyframesView()
        {
            return consumer -> new UIFilmKeyframes(UIModifiersTimelinePanel.this.film.cameraEditor, consumer).absolute();
        }

        @Override
        public Runnable getPickListener()
        {
            return UIModifiersTimelinePanel.this.film::focusInspectorTab;
        }

        @Override
        public UIElement getEditTarget()
        {
            return UIModifiersTimelinePanel.this.film.editArea;
        }

        @Override
        public Supplier<Integer> getEditPanelTopOffset()
        {
            return UIModifiersTimelinePanel.this.film::getEditPanelTopOffsetPx;
        }

        @Override
        public String getUndoId()
        {
            return this.isClipModifiersWorkspace()
                ? "modifiers_clip_keyframe_editor"
                : "modifiers_keyframe_editor";
        }

        @Override
        public void renderBackground(UIContext context, UIKeyframes view)
        {
            Film currentFilm = UIModifiersTimelinePanel.this.film.getData();

            if (currentFilm != null)
            {
                UIReplaysEditor.renderBackground(context, view, currentFilm.camera, 0);
            }
        }

        @Override
        public ModifierTrackPickInteraction getTrackPickInteraction()
        {
            return UIModifiersTimelinePanel.this.film.modifierTrackPick;
        }

        @Override
        public ModifierReplayBindingPickLauncher getBindingPickLauncher()
        {
            return this.isClipModifiersWorkspace()
                ? UIModifiersTimelinePanel.this.film.modifierClipBindingPick
                : UIModifiersTimelinePanel.this.film.modifierBindingPick;
        }

        @Override
        public void editForm(Runnable write)
        {
            Replay replay = this.isClipModifiersWorkspace()
                ? null
                : UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            if (replay == null)
            {
                write.run();

                return;
            }

            /* The value form is not parented to its Form, so announce the write on it. */
            replay.form.preNotify(IValueListener.FLAG_UNMERGEABLE);

            try
            {
                write.run();
            }
            finally
            {
                replay.form.postNotify(IValueListener.FLAG_UNMERGEABLE);
            }
        }

        @Override
        public void onModified()
        {
            UIFilmUndoHandler handler = UIModifiersTimelinePanel.this.film.getUndoHandler();

            if (handler != null)
            {
                handler.markNextUndoUnmergeable();
            }
        }
    }
}
