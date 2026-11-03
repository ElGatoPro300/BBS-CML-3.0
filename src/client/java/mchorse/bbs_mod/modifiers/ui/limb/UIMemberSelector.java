package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Picks one limb or body part of a form: the tree of its forms on the left half and the bones of the form picked in it on
 * the right half, like the Limb selector of a modifier but with no check boxes and no buttons, and with only one row chosen at
 * a time among all the forms. The choice is given as the attachment path the matrices of a form are keyed by (the ids of the
 * body parts from the root form, then the bone: {@code 0/1/arm}); the path of a form itself has no bone, and an empty path is
 * the root form.
 */
public class UIMemberSelector extends UIElement
{
    public static final int ROWS = 8;

    private static final int HEADER = 18;
    private static final int ICON = 18;

    private final UIFormTreeSelector tree;
    private final UIBoneTreeList bones;
    private final Consumer<String> chosen;
    private final UIIcon hidden;

    private boolean showingHidden;
    private Form root;
    private String shownPath;
    private boolean built;
    private String chosenPrefix = "";
    private String chosenRow;

    /**
     * @param title  the label of the picker: it takes the row of the eye, which sits at its right
     * @param chosen called with the attachment path of the row the user clicked
     */
    public UIMemberSelector(IKey title, Consumer<String> chosen)
    {
        this.chosen = chosen;
        this.bones = new UIBoneTreeList((selected) -> this.pick(selected.isEmpty() ? null : selected.get(0)));
        this.bones.background();
        this.tree = new UIFormTreeSelector(this::fill);

        int height = UIStringList.DEFAULT_HEIGHT * ROWS;

        /* The eye above the bones shows the ones the form hides, as in the Limb selector of a modifier */
        this.hidden = new UIIcon(() -> this.showingHidden ? Icons.VISIBLE : Icons.INVISIBLE, (b) ->
        {
            this.showingHidden = !this.showingHidden;
            b.tooltip(this.showingHidden ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
            this.refill();
        });
        this.hidden.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
        this.hidden.relative(this).x(1F, -ICON).y(0).wh(ICON, ICON);
        this.hidden.setVisible(false);

        UILabel label = UI.label(title, HEADER).labelAnchor(0F, 0.5F);

        label.relative(this).xy(0, 0).w(1F, -ICON).h(HEADER);

        this.tree.relative(this).xy(0, HEADER).w(0.5F, -1).h(height);
        this.bones.relative(this).x(0.5F, 1).y(HEADER).w(0.5F, -1).h(height);
        this.h(HEADER + height);
        this.add(label, this.hidden, this.tree, this.bones);
    }

    /**
     * Shows the tree of a form with the row of a path chosen.
     *
     * @param root the root form, or {@code null} for none
     * @param path the attachment path chosen (empty for none)
     */
    public void set(Form root, String path)
    {
        /* The same form with the same row chosen is what is already listed: filling again would scroll the lists back */
        if (this.built && root == this.root && Objects.equals(path, this.shownPath))
        {
            return;
        }

        this.root = root;
        this.shownPath = path;
        this.built = true;

        String prefix = "";
        String row = null;

        if (root != null && path != null && !path.isEmpty())
        {
            Located located = locate(root, path);

            prefix = located.prefix();
            row = located.row();
        }

        this.chosenPrefix = prefix;
        this.chosenRow = row;
        this.tree.setForm(root, prefix);
        this.fill(this.tree.getSelected());
    }

    /** Lists the bones of the form shown again (the eye changed what is listed), keeping the list where it was scrolled. */
    private void refill()
    {
        double scroll = this.bones.scroll.getScroll();

        this.fill(this.tree.getSelected());
        this.bones.scroll.setScroll(scroll);
        this.bones.scroll.clamp();
    }

    /** Lists the bones of a form of the tree; the chosen row is marked when it is one of them. */
    private void fill(UIFormTreeSelector.Node node)
    {
        this.bones.beginCustomFill();

        /* The eye is for a form that hides some of its bones: a model form with disabled bones */
        ModelInstance model = node == null ? null : ModifierLimbTreeFiller.modelOf(node.form());
        Collection<String> disabled = model == null ? null : model.getEffectiveDisabledBones();

        this.hidden.setVisible(disabled != null && !disabled.isEmpty());

        if (node != null)
        {
            ModifierLimbTreeFiller.fillNode(
                this.bones, node.form(), node.prefix(), Set.of(), Set.of(), this.showingHidden, true, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF
            );

            if (this.chosenRow != null && node.prefix().equals(this.chosenPrefix))
            {
                this.bones.setCurrentScroll(this.chosenRow);
            }
        }
    }

    private void pick(String row)
    {
        UIFormTreeSelector.Node node = this.tree.getSelected();
        LimbTarget target = row == null ? null : LimbTarget.parse(row);
        String path = target == null || this.root == null ? null : path(this.root, target);

        if (path == null || node == null)
        {
            return;
        }

        this.chosenPrefix = node.prefix();
        this.chosenRow = row;
        this.shownPath = path;
        this.chosen.accept(path);
    }

    /** @return the attachment path of a limb target of the form, or {@code null} when a body part of its chain is not there */
    static String path(Form root, LimbTarget target)
    {
        Form current = root;
        List<String> ids = new ArrayList<>();

        for (String uid : target.getChain())
        {
            BodyPart part = current.parts.findByUid(uid);

            if (part == null || part.getForm() == null)
            {
                return null;
            }

            ids.add(part.getId());
            current = part.getForm();
        }

        String path = String.join("/", ids);

        return target.isSelf() ? path : StringUtils.combinePaths(path, target.getBone());
    }

    /** Where in the tree an attachment path stands: the prefix of the form and the id of its row in the list of bones. */
    record Located(String prefix, String row)
    {
    }

    /** The reverse of {@link #path}: the body parts the path goes down through, then the rest of it is the bone. */
    static Located locate(Form root, String path)
    {
        String[] segments = path.split("/", -1);
        Form current = root;
        String prefix = "";
        int i = 0;

        for (; i < segments.length; i++)
        {
            BodyPart next = null;

            for (BodyPart part : current.parts.getAllTyped())
            {
                if (part.getForm() != null && part.getId().equals(segments[i]))
                {
                    next = part;

                    break;
                }
            }

            if (next == null)
            {
                break;
            }

            prefix = LimbTarget.childPrefix(prefix, next.getUid());
            current = next.getForm();
        }

        String bone = String.join("/", List.of(segments).subList(i, segments.length));

        return new Located(prefix, prefix + (bone.isEmpty() ? LimbTarget.SELF_SEGMENT : LimbTarget.boneId(bone)));
    }
}
