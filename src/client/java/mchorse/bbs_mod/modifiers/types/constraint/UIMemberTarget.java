package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.ui.limb.UIMemberSelector;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.function.BiConsumer;

/** Chooses any target: a replay, or a bone or a body part of it. */
public class UIMemberTarget extends UIConstraintTarget
{
    private final UIMemberSelector member;

    public UIMemberTarget(BiConsumer<String, String> chosen, Runnable relayout)
    {
        super(chosen, relayout);

        this.replay.tooltip(ConstraintLabels.common("tip.target"));
        this.member = new UIMemberSelector(ConstraintLabels.common("target_member"), this::chooseMember);
    }

    @Override
    public UIElement getMemberElement()
    {
        return this.member;
    }

    /** Whether the target is a bone of a model, which starts somewhere and ends somewhere else. */
    public boolean isBone()
    {
        TargetChoice target = this.getTarget();
        Form form = target.form() == null || target.member().isEmpty() ? null : ConstraintMember.findForm(target.form(), target.member());

        return form instanceof ModelForm && !FormUtils.getPath(form).equals(target.member());
    }

    /** Whether the target is a bone of the same form. */
    public boolean isOwnBone()
    {
        return this.getTarget().own() && this.isBone();
    }

    @Override
    protected boolean hasOwn(Form root)
    {
        return root != null && (!root.parts.getAllTyped().isEmpty() || !FormUtilsClient.getBones(root).isEmpty());
    }

    @Override
    protected String getFirst(Form root, boolean own)
    {
        return "";
    }

    @Override
    protected boolean fillMember(Form form, TargetChoice target)
    {
        boolean shown = form != null && (this.isInFilm() || this.hasOwn(form));

        if (shown)
        {
            this.member.set(form, target.member());
        }

        return shown;
    }
}
