package mchorse.bbs_mod.utils.iris;

/**
 * Iris-extended entity vertex attribute indices for Minecraft 1.21.1 / Iris 1.8+.
 *
 * <p>Vanilla entity slots stay on {@link mchorse.bbs_mod.cubic.render.vao.Attributes}.
 * In 1.21.1, {@code VertexFormat.Builder#padding(int)} advances byte offset without consuming
 * an attribute slot, so {@code IrisVertexFormats.ENTITY} binds:
 * 0=Position, 1=Color, 2=UV0, 3=UV1, 4=UV2, 5=Normal, 6=iris_Entity, 7=mc_midTexCoord, 8=at_tangent.</p>
 */
public final class IrisVertexAttributes
{
    public static final int ENTITY_ID = 6;
    public static final int MID_TEXTURE_UV = 7;
    public static final int TANGENTS = 8;

    private IrisVertexAttributes()
    {}
}
