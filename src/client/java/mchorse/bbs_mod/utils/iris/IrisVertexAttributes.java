package mchorse.bbs_mod.utils.iris;

/**
 * Iris-extended entity vertex attribute indices.
 *
 * <p>Vanilla entity slots stay on {@link mchorse.bbs_mod.cubic.render.vao.Attributes}.
 * Values match Iris entity format mid-texture UV and tangents (historically documented
 * against {@code IrisVertexFormats}).</p>
 */
public final class IrisVertexAttributes
{
    /** Padding / entity-id slots 6–7 are unused by BBS VAOs. */
    public static final int MID_TEXTURE_UV = 8;
    public static final int TANGENTS = 9;

    private IrisVertexAttributes()
    {}
}
