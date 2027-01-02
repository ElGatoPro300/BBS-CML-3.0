package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a target is in the same form as the constraint. It is kept from the form whose stack the constraint is in, going up with {@code ..}: a
 * form that was made with a constraint of its own keeps working when it becomes the body part of another one.
 */
public final class ConstraintMember
{
    private static final String SEPARATOR = "/";
    private static final String UP = "..";
    /** Between the form and its bone in what is moved ({@link #moved}). */
    private static final String BONE = "#";

    /** The bone a bone hangs from. */
    @FunctionalInterface
    public interface BoneParents
    {
        /** @return {@code null} for none */
        String getParent(Form form, String bone);
    }

    private ConstraintMember()
    {}

    public static Form getRoot(Form form)
    {
        Form root = form;

        while (root != null && root.getParent() instanceof BodyPart part && part.getManager() != null)
        {
            root = part.getManager().getOwner();
        }

        return root;
    }

    public static boolean isBodyPart(Form form)
    {
        return form.getParent() instanceof BodyPart;
    }

    /** Whether a form is inside of a framebuffer form: it is in an image, and not in the scene. */
    public static boolean isInImage(Form form)
    {
        Form at = form;

        while (at.getParent() instanceof BodyPart part && part.getManager() != null)
        {
            at = part.getManager().getOwner();

            if (at instanceof FramebufferForm)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * @param owner  the place of the form of the constraint in the tree
     * @param member the target from that form
     * @return the target from the root, or {@code null} when it goes up past it
     */
    public static String toRoot(String owner, String member)
    {
        List<String> path = split(owner);

        for (String segment : split(member))
        {
            if (!segment.equals(UP))
            {
                path.add(segment);
            }
            else if (path.isEmpty())
            {
                return null;
            }
            else
            {
                path.remove(path.size() - 1);
            }
        }

        return String.join(SEPARATOR, path);
    }

    /** The other way around: from the form of the constraint to a target that is known from the root. */
    public static String fromRoot(String owner, String target)
    {
        List<String> from = split(owner);
        List<String> to = split(target);
        List<String> path = new ArrayList<>();
        int common = 0;

        while (common < from.size() && common < to.size() && from.get(common).equals(to.get(common)))
        {
            common += 1;
        }

        for (int i = common; i < from.size(); i++)
        {
            path.add(UP);
        }

        path.addAll(to.subList(common, to.size()));

        return String.join(SEPARATOR, path);
    }

    private static List<String> split(String path)
    {
        return path.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(path.split(SEPARATOR)));
    }

    /** What a constraint moves: a bone of a form of the tree, or the form itself with an empty bone. */
    public static String moved(String form, String bone)
    {
        return form + BONE + bone;
    }

    /**
     * Everything that takes something with it when it is moved: the bone it is on and the ones above, its form, and the same for every form
     * it hangs from, up to the root.
     *
     * @param member a form of the tree, or a bone of one, from the root
     */
    public static List<String> getCarriers(Form root, String member, BoneParents parents)
    {
        List<String> carriers = new ArrayList<>();
        String path = "";
        Form form = root;
        List<String> segments = split(member);
        int at = 0;

        for (; at < segments.size(); at++)
        {
            BodyPart part = getPart(form, segments.get(at));

            if (part == null)
            {
                break;
            }

            addForm(carriers, form, path, part.bone.get(), parents);
            path = path.isEmpty() ? segments.get(at) : path + SEPARATOR + segments.get(at);
            form = part.getForm();
        }

        addForm(carriers, form, path, String.join(SEPARATOR, segments.subList(at, segments.size())), parents);

        return carriers;
    }

    /** The form of a tree that a member is, or that has it when it is a bone. */
    public static Form findForm(Form root, String member)
    {
        Form form = root;

        for (String segment : split(member))
        {
            BodyPart part = getPart(form, segment);

            if (part == null)
            {
                break;
            }

            form = part.getForm();
        }

        return form;
    }

    private static BodyPart getPart(Form form, String segment)
    {
        List<BodyPart> parts = form.parts.getAllTyped();

        for (int i = 0; i < parts.size(); i++)
        {
            if (segment.equals(String.valueOf(i)))
            {
                return parts.get(i).getForm() == null ? null : parts.get(i);
            }
        }

        return null;
    }

    private static void addForm(List<String> carriers, Form form, String path, String bone, BoneParents parents)
    {
        carriers.add(moved(path, ""));

        for (String above = bone; above != null && !above.isEmpty(); above = parents.getParent(form, above))
        {
            carriers.add(moved(path, above));
        }
    }
}
