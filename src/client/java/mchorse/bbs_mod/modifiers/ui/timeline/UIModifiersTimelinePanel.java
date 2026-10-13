package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplaySheetCandidates;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Film dock Modifiers timeline: thin host around {@link UIModifiersTimelineView}.
 */
public class UIModifiersTimelinePanel extends UIElement
{
    public final UIModifiersTimelineView view;

    private final UIFilmPanel film;

    public UIModifiersTimelinePanel(UIFilmPanel film)
    {
        this.film = film;
        this.view = new UIModifiersTimelineView(new FilmHost());
        this.view.relative(this).full(this);
        this.add(this.view);
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }

    public void syncFromFilm()
    {
        this.view.sync();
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
    }

    private class FilmHost implements ModifierTimelineHost
    {
        @Override
        public Form getForm()
        {
            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.form.get();
        }

        @Override
        public ModifierKeyframeMaps getModifierKeyframes()
        {
            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.modifierKeyframes;
        }

        @Override
        public ModifierStack getContextModifierStack()
        {
            Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

            return replay == null ? null : replay.contextModifiers;
        }

        @Override
        public Icon getContextOwnershipIcon()
        {
            return Icons.FILM;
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
            return "modifiers_keyframe_editor";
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
        public Supplier<Map<String, UIKeyframeSheet>> getReplaySheetCandidates()
        {
            return () ->
            {
                Replay replay = UIModifiersTimelinePanel.this.film.replayEditor.getReplay();

                return ModifierReplaySheetCandidates.collectById(replay);
            };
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
