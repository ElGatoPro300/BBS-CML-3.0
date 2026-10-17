package mchorse.bbs_mod.resources;

/** Source-aware path operations. Folder prefixes must end in a slash. */
public final class LinkPaths
{
    private LinkPaths()
    {}

    public static boolean contains(Link parent, Link value)
    {
        return parent != null && value != null && parent.source.equals(value.source)
            && (parent.path.equals(value.path) || (parent.path.endsWith("/") && value.path.startsWith(parent.path)));
    }

    public static Link relocate(Link value, Link from, Link to)
    {
        return contains(from, value) ? new Link(to.source, to.path + value.path.substring(from.path.length())) : value;
    }
}
