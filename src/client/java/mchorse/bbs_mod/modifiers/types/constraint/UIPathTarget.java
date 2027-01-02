package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;

import java.util.List;
import java.util.function.BiConsumer;

/** Chooses a target that has to be a path: only the replays that have one, and which of them when they have several. */
public class UIPathTarget extends UIConstraintTarget
{
    private final UIButton path;

    public UIPathTarget(BiConsumer<String, String> chosen, Runnable relayout)
    {
        super(chosen, relayout);

        this.replay.filter(PathChoice::hasPath);
        this.replay.tooltip(ConstraintLabels.pathTip("target"));
        this.path = new UIButton(IKey.EMPTY, (b) -> PathChoice.open(this.getContext(), this.getForm(), this.getTarget().member(), !this.isInFilm(), this::chooseMember));
        this.path.tooltip(ConstraintLabels.pathTip("target_member"));
    }

    @Override
    public UIElement getMemberElement()
    {
        return this.path;
    }

    @Override
    protected boolean hasOwn(Form root)
    {
        return PathChoice.hasOwnPath(root);
    }

    @Override
    protected String getFirst(Form root, boolean own)
    {
        return PathForm.findAll(root).stream().filter((path) -> !own || !path.isEmpty()).findFirst().orElse("");
    }

    public PathForm getPath()
    {
        return PathForm.find(this.getTarget().form(), this.getTarget().member());
    }

    @Override
    protected boolean fillMember(Form form, TargetChoice target)
    {
        List<String> paths = PathForm.findAll(form);

        this.path.label = !this.isInFilm() && !target.own() ? UIKeys.GENERAL_NONE : PathChoice.getLabel(form, target.member());

        if (!this.isInFilm())
        {
            return target.own() || PathChoice.hasOwnPath(form);
        }

        return target.own() || paths.size() > 1 || paths.size() == 1 && !paths.contains(target.member());
    }
}
