package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.MobBoneTree;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Pair;

import java.util.HashSet;

public class UIBodyPartEditor extends UIScrollView
{
    public UIButton pick;
    public UIToggle useTarget;
    public UIToggle hole;
    public UIBoneTreeList bone;
    public UISearchList<String> boneSearch;
    public UIIcon hiddenToggle;
    public UIPropTransform transform;

    private final UIFormEditor editor;

    private BodyPart part;
    private ModelInstance model;
    private boolean showHidden;

    public UIBodyPartEditor(UIFormEditor editor)
    {
        this.editor = editor;

        this.pick = new UIButton(UIKeys.FORMS_EDITOR_PICK_FORM, (b) ->
        {
            UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

            this.editor.openFormList(current.part.getForm(), (f) ->
            {
                current.part.setForm(FormUtils.copy(f));

                Form partForm = current.part.getForm();

                if (partForm instanceof ModelForm m)
                {
                    m.boneTracks.set(false);
                }

                if (partForm != null && partForm.getFormId().contains("particle"))
                {
                    current.part.useTarget.set(true);

                    this.useTarget.setValue(true);
                }

                this.editor.refreshFormList();
                this.editor.switchEditor(partForm);
            });
        });

        this.useTarget = new UIToggle(UIKeys.FORMS_EDITOR_USE_TARGET, (b) ->
        {
            if (this.part != null)
            {
                this.part.useTarget.set(b.getValue());
            }
        });

        this.hole = new UIToggle(UIKeys.FORMS_EDITOR_HOLE, (b) ->
        {
            if (this.part != null)
            {
                this.part.hole.set(b.getValue());
            }
        });
        this.hole.tooltip(UIKeys.FORMS_EDITOR_HOLE_TOOLTIP);

        this.bone = new UIBoneTreeList((l) ->
        {
            if (!l.isEmpty())
            {
                this.part.bone.set(l.get(0));
            }
        });
        this.bone.background().h(UIConstants.LIST_ITEM_HEIGHT * 6);
        this.boneSearch = new UISearchList<>(this.bone);
        this.boneSearch.label(UIKeys.GENERAL_SEARCH);
        this.boneSearch.h(UIConstants.LIST_ITEM_HEIGHT * 6 + 20);

        /* As the tree of bones of the pose: the eye lists the bones a model hides, when it has some */
        this.hiddenToggle = new UIIcon(() -> this.showHidden ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.toggleHidden());
        this.hiddenToggle.relative(this.boneSearch).x(1F, -20).y(0).wh(20, 20);
        this.boneSearch.add(this.hiddenToggle);

        this.transform = new UIPropTransform().callbacks(() -> this.part.transform);

        this.pick.keys().register(Keys.FORMS_EDIT, this.pick::clickItself);

        this.column(UIConstants.MARGIN).vertical().stretch().scroll().padding(UIConstants.SCROLL_PADDING);
        this.scroll.cancelScrolling();
    }

    public BodyPart getPart()
    {
        return this.part;
    }

    public void setPart(BodyPart part, Form form)
    {
        this.part = part;

        this.removeAll();

        this.useTarget.setValue(part.useTarget.get());
        this.hole.setValue(part.hole.get());
        this.model = form instanceof ModelForm modelForm ? ModelFormRenderer.getModel(modelForm) : null;

        boolean hidesBones = this.model != null && !this.model.getEffectiveDisabledBones().isEmpty();

        /* A part that hangs from a hidden bone shows it, so the list never loses the bone it is on */
        this.showHidden = hidesBones && this.model.getEffectiveDisabledBones().contains(part.bone.get());
        this.hiddenToggle.setVisible(hidesBones);
        this.hiddenToggle.tooltip(this.showHidden ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
        this.boneSearch.search.w(1F, hidesBones ? -20 : 0);
        this.fillBones(form);
        this.bone.setCurrentScroll(part.bone.get());

        UISection formSection = new UISection(UIKeys.FORMS_EDITOR_FORM, this.pick, this.useTarget, this.hole);
        this.add(formSection);

        if (!this.bone.getList().isEmpty())
        {
            UISection boneSection = new UISection(UIKeys.FORMS_EDITOR_BONE, this.boneSearch);
            this.add(boneSection);
        }

        UISection transformSection = new UISection(UIKeys.FORMS_EDITOR_LIMB_TRANSFORMS, this.transform);
        this.add(transformSection);

        this.transform.setTransform(part.transform.get());

        this.scroll.setScroll(0);
        this.resize();
    }

    /** The bones of the form as a tree: the rig of a model, the dotted names of a mob (shown by their last part); any other form gets a flat list. */
    private void fillBones(Form form)
    {
        if (this.model != null)
        {
            this.bone.fillBones(this.model.model, this.showHidden ? null : this.model.getEffectiveDisabledBones());
        }
        else if (form instanceof MobForm)
        {
            this.bone.beginCustomFill();
            MobBoneTree.fill(this.bone, FormUtilsClient.getBones(form), (id) -> id, new HashSet<>());
            this.bone.finishCustomFill();
        }
        else
        {
            this.bone.fillFlat(FormUtilsClient.getBones(form));
        }
    }

    /** Lists the bones the model hides, or leaves them out again; the selected bone and the text of the search stay. */
    private void toggleHidden()
    {
        if (this.model == null || this.part == null)
        {
            return;
        }

        this.showHidden = !this.showHidden;
        this.hiddenToggle.tooltip(this.showHidden ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
        this.bone.fillBones(this.model.model, this.showHidden ? null : this.model.getEffectiveDisabledBones());
        this.bone.filter(this.boneSearch.search.getText());
        this.bone.setCurrentScroll(this.part.bone.get());
    }

    public void pickBone(Pair<Form, String> pair)
    {
        /* Ctrl + clicking to pick the parent bone to attach to */
        if (this.part != null && this.bone.getList().contains(pair.b) && this.part.getManager().getOwner() == pair.a)
        {
            this.part.bone.set(pair.b);
            this.bone.setCurrentScroll(pair.b);
        }
    }
}
