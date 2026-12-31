package mchorse.bbs_mod.mcp.tools;

/** What the user can let the tools do, one group at a time. */
public enum McpPermission
{
    /** Look at films, assets and pictures of the viewport */
    READ("read"),
    /** Change documents that the user can undo */
    EDIT("edit"),
    /** Add, replace or delete files */
    FILES("files"),
    /** Record videos */
    EXPORT("export"),
    /** Run commands and change the world */
    WORLD("world");

    public final String id;

    McpPermission(String id)
    {
        this.id = id;
    }
}
