package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.chains.ChainControl;
import mchorse.bbs_mod.cubic.chains.ChainControls;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared keyframe editor for per-chain solver tracks ({@code ik} and {@code physics}):
 * picks a configured chain by bone name and edits its scalar overrides without overwriting
 * untouched parameters.
 */
public abstract class UIChainKeyframeFactory <C extends ChainControl<C>, S extends ChainControls<C, S>> extends UIKeyframeFactory<S>
{
    public UIStringList chains;

    private final List<UIElement> inputs = new ArrayList<>();

    protected ModelForm form;
    protected String selected = "";

    private boolean syncing;

    public UIChainKeyframeFactory(Keyframe<S> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;

        if (sheet != null && sheet.property != null)
        {
            Form owner = FormUtils.getForm(sheet.property);

            if (owner instanceof ModelForm modelForm)
            {
                this.form = modelForm;
            }
        }

        this.chains = new UIStringList((list) ->
        {
            this.selected = list.isEmpty() ? "" : list.get(0);
            this.display();
        });
        this.chains.background().h(UIConstants.LIST_ITEM_HEIGHT * 6);
    }

    public String getSelected()
    {
        return this.selected;
    }

    @Override
    public void update()
    {
        super.update();
        this.display();
    }

    protected <T extends UIElement> T input(T element)
    {
        this.inputs.add(element);

        return element;
    }

    protected void setup(UIElement... rows)
    {
        this.fillChains();

        UIElement column = UI.column(this.chains);

        column.add(rows);
        this.scroll.add(column);

        this.display();
    }

    protected abstract boolean hasChain(FormBone bone);

    protected abstract void sync(C control);

    protected abstract C configControl(String bone);

    /** The bones the track can key: the ones with a configured chain by default. */
    protected List<String> chainBones()
    {
        List<String> bones = new ArrayList<>();

        if (this.form != null)
        {
            for (BaseValue value : this.form.bones.getAll())
            {
                if (value instanceof FormBone bone && this.hasChain(bone))
                {
                    bones.add(bone.getId());
                }
            }
        }

        return bones;
    }

    private void fillChains()
    {
        List<String> bones = this.chainBones();

        Collections.sort(bones);
        this.chains.setList(bones);

        if (!bones.isEmpty())
        {
            this.selected = bones.get(0);
            this.chains.setCurrentScroll(this.selected);
        }
    }

    private void display()
    {
        boolean hasSelection = !this.selected.isEmpty();

        for (UIElement input : this.inputs)
        {
            input.setEnabled(hasSelection);
        }

        if (!hasSelection)
        {
            return;
        }

        C control = this.displayControl(this.selected);

        this.syncing = true;

        try
        {
            this.sync(control);
        }
        finally
        {
            this.syncing = false;
        }
    }

    private C displayControl(String bone)
    {
        S controls = this.keyframe.getValue();

        if (controls != null && controls.controls.containsKey(bone))
        {
            return controls.controls.get(bone);
        }

        return this.configControl(bone);
    }

    protected void edit(Consumer<C> mutation)
    {
        this.edit(0, mutation);
    }

    /** An edit that is undone on its own, and not along with the ones before it. */
    protected void step(Consumer<C> mutation)
    {
        this.edit(IValueListener.FLAG_UNMERGEABLE, mutation);
    }

    @SuppressWarnings("unchecked")
    private void edit(int flag, Consumer<C> mutation)
    {
        if (this.syncing || this.selected.isEmpty() || this.editor == null || this.editor.getGraph() == null)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
        {
            if (sheet.channel.getFactory() != this.keyframe.getFactory())
            {
                continue;
            }

            for (Keyframe frame : sheet.selection.getSelected())
            {
                if (frame.getValue() instanceof ChainControls<?, ?> rawControls)
                {
                    S controls = (S) rawControls;

                    frame.preNotify(flag);

                    boolean fresh = !controls.controls.containsKey(this.selected);
                    C control = controls.get(this.selected);

                    if (fresh)
                    {
                        control.copy(this.configControl(this.selected));
                    }

                    mutation.accept(control);
                    frame.postNotify();
                }
            }
        }
    }
}
