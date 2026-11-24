package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.CollectionUtils;

/**
 * Form property paths with <b>stable</b> body-part segments.
 *
 * <p>{@link FormUtils#getProperty} addresses a nested form by the body part's
 * list position ({@code 1/0/transform}), which points at another part once parts
 * are removed or reordered. A stable path uses the body part's persistent id
 * ({@code BodyPart#getUid()}) instead ({@code p3a9f21c/transform}). Paths saved
 * before persistent ids still resolve: the old position became the id on load.
 * Segments that are property names, and anything that cannot be resolved, are
 * kept as written. Zero-UI.
 */
public final class FormPropertyPaths
{
    private FormPropertyPaths()
    {
    }

    /**
     * @param path a positional property path, relative to {@code root}
     */
    public static String toStable(Form root, String path)
    {
        return convert(root, path, true);
    }

    /**
     * @param path a stable (or legacy positional) path, relative to {@code root}
     */
    public static String toPositional(Form root, String path)
    {
        return convert(root, path, false);
    }

    /**
     * Property addressed by a stable path, or {@code null}.
     */
    public static BaseValueBasic getProperty(Form root, String stablePath)
    {
        return FormUtils.getProperty(root, toPositional(root, stablePath));
    }

    private static String convert(Form root, String path, boolean stable)
    {
        if (root == null || path == null || path.indexOf(FormUtils.PATH_SEPARATOR) < 0)
        {
            return path;
        }

        String[] segments = path.split(FormUtils.PATH_SEPARATOR, -1);
        StringBuilder out = new StringBuilder();
        Form current = root;

        for (int i = 0; i < segments.length; i++)
        {
            String segment = segments[i];
            String next = segment;

            if (current != null && !current.getAllMap().containsKey(segment))
            {
                BodyPart part = stable ? byPosition(current, segment) : byUidOrPosition(current, segment);

                if (part != null)
                {
                    next = stable ? part.getUid() : part.getId();
                    current = part.getForm();
                }
                else
                {
                    current = null;
                }
            }

            if (i > 0)
            {
                out.append(FormUtils.PATH_SEPARATOR);
            }

            out.append(next);
        }

        return out.toString();
    }

    private static BodyPart byUidOrPosition(Form form, String segment)
    {
        BodyPart part = form.parts.findByUid(segment);

        return part != null ? part : byPosition(form, segment);
    }

    private static BodyPart byPosition(Form form, String segment)
    {
        try
        {
            return CollectionUtils.getSafe(form.parts.getAllTyped(), Integer.parseInt(segment));
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }
}
