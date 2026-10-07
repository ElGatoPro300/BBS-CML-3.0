package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFilterMode;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.values.UIValues;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared inspector chrome for a modifier instance (enabled, envelope, scope,
 * limb filter). Type-specific fields live in subclasses.
 */
public abstract class UIModifierPanel extends UIElement
{
    private static final int BONE_ROWS = 8;

    public final UIToggle enabled;
    public final UITrackpad envelope;
    public final UIButton scopeButton;
    public final UIToggle whitelist;
    public final UILabel limbsLabel;
    public final UIBoneTreeList bones;

    protected Form form;
    protected Modifier modifier;
    private boolean suppressTargetSync;

    protected UIModifierPanel()
    {
        this.enabled = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_ENABLED, true, (b) ->
        {
            if (this.modifier != null)
            {
                this.modifier.enabled.set(b.getValue());
            }
        });
        UIValues.resettable(this.enabled, () -> this.modifier == null ? null : this.modifier.enabled, () ->
        {
            if (this.modifier != null)
            {
                this.enabled.setValue(this.modifier.enabled.get());
            }
        });

        this.envelope = new UITrackpad((v) ->
        {
            if (this.modifier != null)
            {
                this.modifier.envelope.set(v.floatValue());
            }
        });
        this.envelope.limit(0D, 1D);
        UIValues.resettable(this.envelope, () -> this.modifier == null ? null : this.modifier.envelope, () ->
        {
            if (this.modifier != null)
            {
                this.envelope.setValue(this.modifier.envelope.get());
            }
        });

        this.scopeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM, (b) -> this.cycleScope());
        this.whitelist = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_MODE_WHITELIST, true, (b) -> this.writeMode(b.getValue()));

        this.limbsLabel = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS);
        this.bones = new UIBoneTreeList((selected) -> this.writeTargets(selected));
        this.bones.multi();
        this.bones.background();
        this.bones.h(UIStringList.DEFAULT_HEIGHT * BONE_ROWS);

        this.column(4).vertical().stretch();
    }

    /**
     * Builds the column after the subclass has created type-specific widgets.
     * Subclasses must call this at the end of their constructor.
     */
    protected final void mountLayout()
    {
        this.add(
            this.enabled,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ENVELOPE, this.envelope),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE, this.scopeButton),
            this.whitelist
        );
        this.addTypeControls();
        this.add(this.limbsLabel, this.bones);
    }

    /**
     * Type-specific rows (e.g. amount/speed) go between filter mode and the limb tree.
     */
    protected void addTypeControls()
    {
    }

    public void setForm(Form form)
    {
        this.form = form;
    }

    public void fill(Modifier modifier)
    {
        this.modifier = modifier;
        this.suppressTargetSync = true;

        try
        {
            this.enabled.setValue(modifier.enabled.get());
            this.envelope.setValue(modifier.envelope.get());
            this.refreshScopeChrome();
            this.fillTypeFields();
        }
        finally
        {
            this.suppressTargetSync = false;
        }
    }

    protected abstract void fillTypeFields();

    private void cycleScope()
    {
        if (this.modifier == null)
        {
            return;
        }

        ModifierScope[] values = ModifierScope.values();
        ModifierScope current = this.modifier.targetFilter.getScope();
        int next = (current.ordinal() + 1) % values.length;

        this.modifier.targetFilter.scope.set(values[next].id);
        this.refreshScopeChrome();
    }

    private void writeMode(boolean whitelistMode)
    {
        if (this.modifier == null || this.suppressTargetSync)
        {
            return;
        }

        this.modifier.targetFilter.mode.set(whitelistMode
            ? ModifierFilterMode.WHITELIST.id
            : ModifierFilterMode.BLACKLIST.id);
    }

    private void writeTargets(List<String> selected)
    {
        if (this.modifier == null || this.suppressTargetSync)
        {
            return;
        }

        this.modifier.targetFilter.targets.set(new HashSet<>(selected));
    }

    private void refreshScopeChrome()
    {
        if (this.modifier == null)
        {
            return;
        }

        ModifierScope scope = this.modifier.targetFilter.getScope();

        this.scopeButton.label = this.scopeLabel(scope);
        this.whitelist.setValue(this.modifier.targetFilter.getMode() == ModifierFilterMode.WHITELIST);

        boolean filterVisible = scope == ModifierScope.LIMB || scope == ModifierScope.BODY_PART;

        this.whitelist.setVisible(filterVisible);
        this.limbsLabel.setVisible(scope == ModifierScope.LIMB);
        this.bones.setVisible(scope == ModifierScope.LIMB);

        if (scope == ModifierScope.LIMB)
        {
            this.fillBoneTree();
        }
        else
        {
            this.bones.clear();
        }
    }

    private void fillBoneTree()
    {
        boolean previous = this.suppressTargetSync;

        this.suppressTargetSync = true;

        try
        {
            this.bones.clear();

            if (this.form instanceof ModelForm modelForm)
            {
                ModelInstance instance = ModelFormRenderer.getModel(modelForm);

                if (instance != null && instance.model != null)
                {
                    this.bones.fillBones(instance.model, null);
                }
            }

            Set<String> targets = this.modifier.targetFilter.targets.get();

            this.bones.setCurrent(new ArrayList<>(targets));
        }
        finally
        {
            this.suppressTargetSync = previous;
        }
    }

    private IKey scopeLabel(ModifierScope scope)
    {
        switch (scope)
        {
            case LIMB:
                return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB;
            case BODY_PART:
                return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_BODY_PART;
            case FORM:
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM;
        }
    }
}
