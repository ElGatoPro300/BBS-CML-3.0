package mchorse.bbs_mod.rendering.soft;

/** Which faces of a soft mesh are drawn. */
public enum SoftFaceMode
{
    /** Camera-facing faces only: cleaner colors. */
    ONE_SIDED,
    /** Back faces first, then front faces, so translucent shells show their interior. */
    TWO_SIDED
}
