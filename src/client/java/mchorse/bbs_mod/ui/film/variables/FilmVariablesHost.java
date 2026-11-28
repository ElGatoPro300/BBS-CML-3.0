package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** The Variables panel in the film dock: local variables of the selected replay, global variables of the film. */
public final class FilmVariablesHost implements VariablesHost
{
    private final UIFilmPanel film;

    public FilmVariablesHost(UIFilmPanel film)
    {
        this.film = film;
    }

    @Override
    public List<VariableScope> getScopes()
    {
        return List.of(VariableScope.LOCAL, VariableScope.GLOBAL);
    }

    @Override
    public VariableScope getDefaultScope()
    {
        return VariableScope.GLOBAL;
    }

    @Override
    public VariableTracks getStore(VariableScope scope)
    {
        Film data = this.film.getData();

        if (data == null)
        {
            return null;
        }

        if (scope == VariableScope.GLOBAL)
        {
            return data.globalVariables;
        }

        Replay replay = this.film.replayEditor.getReplay();

        return replay == null ? null : replay.localVariables;
    }

    @Override
    public void onKeyPicked()
    {
        this.film.focusInspectorTab();
    }

    @Override
    public UIKeyframes createView(Consumer<Keyframe> picked)
    {
        return new UIFilmKeyframes(this.film.cameraEditor, picked).absolute();
    }

    @Override
    public int getDuration()
    {
        Film data = this.film.getData();

        return data == null ? 0 : data.camera.calculateDuration();
    }

    @Override
    public void renderBackground(UIContext context, UIKeyframes view)
    {
        Film data = this.film.getData();

        if (data != null)
        {
            UIReplaysEditor.renderBackground(context, view, data.camera, 0);
        }
    }

    @Override
    public Set<String> collectIssues()
    {
        Set<String> issues = new LinkedHashSet<>();
        Film data = this.film.getData();

        if (data != null)
        {
            issues.addAll(data.clipModifierKeyframes.getExpressionIssues());

            for (Replay replay : data.replays.getAllTyped())
            {
                issues.addAll(replay.modifierKeyframes.getExpressionIssues());
            }

            for (Clip clip : data.camera.get())
            {
                if (clip instanceof MathClip math)
                {
                    issues.addAll(math.getVariableIssues());
                }
            }
        }

        return issues;
    }

    @Override
    public void clearIssues()
    {
        Film data = this.film.getData();

        if (data == null)
        {
            return;
        }

        data.clipModifierKeyframes.clearExpressionIssues();

        for (Replay replay : data.replays.getAllTyped())
        {
            replay.modifierKeyframes.clearExpressionIssues();
        }

        for (Clip clip : data.camera.get())
        {
            if (clip instanceof MathClip math)
            {
                math.clearVariableIssues();
            }
        }
    }

    /** The picked key is edited in the Inspector of the film, as the keys of the Modifiers timeline are. */
    @Override
    public UIElement getEditTarget()
    {
        return this.film.editArea;
    }

    @Override
    public int getEditTopOffset()
    {
        return this.film.getEditPanelTopOffsetPx();
    }

    @Override
    public String getUndoId()
    {
        return "variables_keyframe_editor";
    }

    @Override
    public List<String> getReferenceTexts()
    {
        return VariableReferences.texts(this.film.getData());
    }
}
