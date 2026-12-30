package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.ValueModelDebug;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIDebugOverlayContextMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.utils.BoneSelection;
import mchorse.bbs_mod.ui.utils.IBoneSelectionHost;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UIDataContextMenu;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.presets.DataManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Shared base class for per-bone model form panels (IK and physics).
 */
public abstract class UIBoneListFormPanel extends UIFormPanel<ModelForm>
{
    public UIBoneTreeList bones;
    public UISearchList<String> bonesSearch;

    protected List<String> availableBones = Collections.emptyList();
    protected String selectedBone = "";
    protected ModelInstance modelInstance;
    protected String presetGroup = "";

    private final BoneSelection detachedSelection = new BoneSelection();

    protected static UITrackpad axisTrackpad(Consumer<Double> callback, int color, IKey tooltip)
    {
        UITrackpad trackpad = new UITrackpad(callback).limit(-180, 180).degrees();

        trackpad.textbox.setColor(color);
        trackpad.tooltip(tooltip);

        return trackpad;
    }

    protected UISection section(IKey title, String id, boolean defaultExpanded)
    {
        UISection s = new UISection(title).stateId(id);

        if (!defaultExpanded)
        {
            s.setExpanded(false);
            s.animation.set(0F);
        }

        return s;
    }

    public UIBoneListFormPanel(UIForm editor)
    {
        super(editor);

        this.bones = new UIBoneTreeList((l) ->
        {
            this.selectedBone = l.isEmpty() ? "" : l.get(0);
            this.boneSelection().set(this.selectedBone);
            this.updateFields();
        });
        this.bones.background();

        this.bonesSearch = new UISearchList<>(this.bones);
        this.bonesSearch.label(UIKeys.GENERAL_SEARCH);
        this.bonesSearch.h(20 + UIConstants.LIST_ITEM_HEIGHT * 8);
    }

    protected UIToggle createDebugToggle(IKey label, ValueModelDebug config)
    {
        UIToggle toggle = new UIToggle(label, (b) ->
        {
            if (config != null)
            {
                config.enabled.set(b.getValue());
            }
        });

        if (config != null)
        {
            toggle.setValue(config.enabled.get());
            toggle.context(() -> new UIDebugOverlayContextMenu(config));
        }

        return toggle;
    }

    protected UIElement debugRow(UIToggle debug, ValueModelDebug config)
    {
        UIIcon settings = new UIIcon(Icons.GEAR, (b) -> this.getContext().replaceContextMenu(new UIDebugOverlayContextMenu(config)));

        settings.tooltip(UIKeys.MODEL_DEBUG_CONFIGURE);
        settings.wh(20, 14);

        UIElement row = new UIElement();
        row.row(0).preferred(0).height(14);
        row.add(debug, settings);

        return row;
    }

    protected void bonePresets(DataManager manager, String copyId, IKey copy, IKey paste, IKey reset, IKey save, IKey name)
    {
        this.bones.context(() -> new UIDataContextMenu(manager, this.presetGroup, this::toPresetData, this::applyPresetData).tooltips(copyId, copy, paste, reset, save, name));
    }

    protected abstract MapType toPresetData();

    protected abstract void applyPresetData(MapType map);

    protected abstract void updateFields();

    protected abstract void setElementsEnabled(boolean enabled);

    @Override
    public void startEdit(ModelForm form)
    {
        super.startEdit(form);

        ModelInstance model = ModelFormRenderer.getModel(form);

        this.modelInstance = model;
        this.presetGroup = this.resolvePresetGroup(form, model);
        this.selectedBone = "";

        if (model == null || model.model == null)
        {
            this.availableBones = Collections.emptyList();
            this.bones.clear();
            this.setElementsEnabled(false);
            this.updateFields();
        }
        else
        {
            List<String> bones = new ArrayList<>(model.model.getGroupKeysInHierarchyOrder());
            bones.removeIf(model.getEffectiveDisabledBones()::contains);
            this.availableBones = bones;

            this.bones.fillBones(model.model, model.getEffectiveDisabledBones());
            this.bones.filter(this.bonesSearch.search.getText());
            this.setElementsEnabled(true);

            if (!this.pickBoneInList(this.boneSelection().get()))
            {
                this.selectBone(bones.isEmpty() ? "" : bones.get(0));
            }
        }

        this.options.resize();
    }

    public String getSelectedBone()
    {
        return this.selectedBone;
    }

    protected void selectBone(String bone)
    {
        this.selectedBone = bone == null ? "" : bone;

        if (!this.selectedBone.isEmpty())
        {
            this.bones.setCurrentScroll(this.selectedBone);
        }

        this.updateFields();
    }

    public boolean pickBoneInList(String bone)
    {
        if (bone == null || bone.isEmpty() || !this.availableBones.contains(bone))
        {
            return false;
        }

        this.selectBone(bone);
        this.boneSelection().set(bone);

        return true;
    }

    protected BoneSelection boneSelection()
    {
        UIElement p = this.getParent();

        while (p != null)
        {
            if (p instanceof IBoneSelectionHost host)
            {
                return host.getBoneSelection();
            }

            p = p.getParent();
        }

        return this.detachedSelection;
    }

    protected FormBone selectedFormBone()
    {
        return this.form == null || this.selectedBone.isEmpty() ? null : this.form.bones.getBone(this.selectedBone);
    }

    protected <V> V readBone(Function<FormBone, V> getter, V fallback)
    {
        FormBone bone = this.selectedFormBone();

        return bone == null ? fallback : getter.apply(bone);
    }

    protected void editBone(Consumer<FormBone> edit)
    {
        if (this.form == null || this.selectedBone.isEmpty())
        {
            return;
        }

        edit.accept(this.form.bones.getOrCreate(this.selectedBone));
    }

    protected void resetBone(UIElement element, Function<FormBone, BaseValue> getter)
    {
        UIValues.resettable(element, () -> this.readBone(getter, null), this::updateFields);
    }

    protected String resolvePresetGroup(ModelForm form, ModelInstance model)
    {
        return form == null ? "" : (form.model.get() == null ? "" : form.model.get());
    }
}
