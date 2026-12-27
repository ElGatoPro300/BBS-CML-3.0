package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/** The one place that tells which strings of a document are references, for the export and for the import. */
public final class ProjectReferenceWalker
{
    private static final Set<String> PLAIN_TEXT = Set.of("name", "description", "thumbnail", "uuid");

    private ProjectReferenceWalker()
    {}

    public interface Visitor
    {
        /** @return the string to keep in the document: the same one, or its replacement */
        String visit(ReferenceRole role, String value) throws IOException;
    }

    /**
     * Walks the document in place.
     *
     * @param film whether it is a film, and not the document of an asset (a model, a particle effect)
     */
    public static void walk(BaseType data, boolean film, Visitor visitor) throws IOException
    {
        walk(data, "", film, visitor);
    }

    private static void walk(BaseType data, String owner, boolean film, Visitor visitor) throws IOException
    {
        if (data == null)
        {
            return;
        }

        if (data.isMap())
        {
            MapType map = data.asMap();

            for (String key : List.copyOf(map.keys()))
            {
                BaseType child = map.get(key);
                String childOwner = film ? filmOwner(key, owner) : key;

                if (child != null && child.isString())
                {
                    String value = child.asString();
                    String result = visit(childOwner, value, film, visitor);

                    if (!result.equals(value))
                    {
                        map.putString(key, result);
                    }
                }
                else
                {
                    walk(child, childOwner, film, visitor);
                }
            }
        }
        else if (data.isList())
        {
            ListType list = data.asList();

            for (int i = 0; i < list.size(); i++)
            {
                BaseType child = list.get(i);

                if (child != null && child.isString())
                {
                    String value = child.asString();
                    String result = visit(owner, value, film, visitor);

                    if (!result.equals(value))
                    {
                        list.elements.set(i, new StringType(result));
                    }
                }
                else
                {
                    walk(child, owner, film, visitor);
                }
            }
        }
    }

    /** The values of a track belong to the property it animates, and a track of a body part is keyed by its path (0/1/model). */
    private static String filmOwner(String key, String owner)
    {
        return key.equals("value") || key.equals("keyframes") ? owner : key.substring(key.lastIndexOf('/') + 1);
    }

    private static String visit(String owner, String value, boolean film, Visitor visitor) throws IOException
    {
        ReferenceRole role = role(owner, value, film);

        return role == null ? value : visitor.visit(role, value);
    }

    private static ReferenceRole role(String owner, String value, boolean film)
    {
        if (value.isEmpty() || PLAIN_TEXT.contains(owner))
        {
            return null;
        }

        if (owner.equals("structure_file"))
        {
            return value.startsWith(ProjectReferenceFiles.ASSETS) ? ReferenceRole.ASSET : ReferenceRole.STRUCTURE_FILE;
        }

        /* Before the links: "assets:" of a structure is relative to its folder */
        if (film && owner.equals("structure"))
        {
            return ReferenceRole.STRUCTURE;
        }

        if (value.startsWith(ProjectReferenceFiles.ASSETS))
        {
            return ReferenceRole.ASSET;
        }

        if (value.contains(":"))
        {
            return null;
        }

        if (owner.equals("model"))
        {
            return ReferenceRole.MODEL;
        }

        if (owner.equals("effect"))
        {
            return ReferenceRole.PARTICLE;
        }

        if (film)
        {
            return owner.equals("font") ? ReferenceRole.FONT : null;
        }

        return value.startsWith("#") ? null : ReferenceRole.RELATIVE;
    }
}
