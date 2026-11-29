package mchorse.bbs_mod.utils.iris;

/**
 * Iris-extended entity vertex attribute indices for Minecraft 1.20.4 / Iris 1.7.
 *
 * <p>Vanilla entity slots stay on {@link mchorse.bbs_mod.cubic.render.vao.Attributes}.
 * In 1.20.4, {@code VertexFormats.PADDING_ELEMENT} occupies an attribute slot in
 * {@code IrisVertexFormats.ENTITY}, so it binds:
 * 0=Position, 1=Color, 2=UV0, 3=UV1, 4=UV2, 5=Normal, 6=Padding, 7=iris_Entity, 8=mc_midTexCoord, 9=at_tangent.</p>
 */
public final class IrisVertexAttributes
{
    public static final int ENTITY_ID = 7;
    public static final int MID_TEXTURE_UV = 8;
    public static final int TANGENTS = 9;

    private IrisVertexAttributes()
    {}
}
