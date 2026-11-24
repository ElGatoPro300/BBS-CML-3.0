package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The bones of a form as a tree: the rig of a model form, the dotted names of a mob. The bone tracks of a replay and the ones of a Pose
 * Overlay both nest their tracks with it.
 */
public final class PoseBoneHierarchy
{
    private static final int TRACK_HUE_COUNT = 12;

    private PoseBoneHierarchy()
    {}

    /**
     * @return the name a bone shows under its parent: a mob names its bones by the whole path ({@code body.head.reins}) and shows the
     *         last part, since the tree already says where it hangs; the bones of a model keep their name
     */
    public static String shortName(Form form, String bone)
    {
        int dot = bone.lastIndexOf('.');

        return form instanceof MobForm && dot >= 0 && dot < bone.length() - 1 ? bone.substring(dot + 1) : bone;
    }

    /** @return the colour of the tracks of the bones of the {@code index}th parent: the hues go round, as the bone tracks of a replay do */
    public static int trackColor(int index)
    {
        return Colors.HSVtoRGB((index % TRACK_HUE_COUNT) / (float) TRACK_HUE_COUNT, 0.7F, 0.7F).getRGBColor();
    }

    public static final class Node
    {
        public final String id;
        public final List<Node> children = new ArrayList<>();

        public Node(String id)
        {
            this.id = id;
        }
    }

    /**
     * @param roots    the bones with no parent
     * @param parentOf the name of the parent of a bone, or {@code null} for a root
     */
    public record Tree(List<Node> roots, Function<String, String> parentOf)
    {}

    /**
     * @param showHidden whether the bones a model hides in its configuration are listed too
     * @return the tree of the bones of the form, or {@code null} when the form has no rig to nest them by
     */
    public static Tree of(Form form, boolean showHidden)
    {
        if (form instanceof ModelForm cubicForm)
        {
            ModelInstance model = ModelFormRenderer.getModel(cubicForm);

            if (model == null)
            {
                return null;
            }

            return new Tree(nodes(model.model, model.model.getRootGroupKeys(), showHidden ? null : model.getEffectiveDisabledBones()), model.model::getParentGroupKey);
        }

        if (form instanceof MobForm mobForm)
        {
            Map<String, Node> nodes = new LinkedHashMap<>();
            List<Node> roots = new ArrayList<>();
            Function<String, String> parentOf = (bone) -> bone.contains(".") ? bone.substring(0, bone.lastIndexOf('.')) : nodes.containsKey("root") && !bone.equals("root") ? "root" : null;

            for (String bone : ((MobFormRenderer) FormUtilsClient.getRenderer(mobForm)).getBones())
            {
                nodes.put(bone, new Node(bone));
            }

            for (Node node : nodes.values())
            {
                Node parent = nodes.get(parentOf.apply(node.id));

                if (parent == null)
                {
                    roots.add(node);
                }
                else
                {
                    parent.children.add(node);
                }
            }

            return new Tree(roots, parentOf);
        }

        return null;
    }

    private static List<Node> nodes(IModel model, Collection<String> bones, Collection<String> disabledBones)
    {
        List<Node> nodes = new ArrayList<>();

        for (String bone : bones)
        {
            List<Node> children = nodes(model, model.getDirectChildrenKeys(bone), disabledBones);

            if (disabledBones == null || !disabledBones.contains(bone))
            {
                Node node = new Node(bone);

                node.children.addAll(children);
                nodes.add(node);
            }
            else
            {
                nodes.addAll(children);
            }
        }

        return nodes;
    }
}
