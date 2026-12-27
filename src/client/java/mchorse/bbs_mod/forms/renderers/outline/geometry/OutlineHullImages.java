package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The image each part of the hull of a skinned model ({@link OutlineBobjHull}) is drawn with, as in the body: the one its bone has, or else the one of its mesh when the model is an imported scene,
 * which has a material for each. It takes the place of the texture of the form wherever a draw has it: the image the outline is cut and painted by, its silhouette, and the mask of the glint. A slot
 * that holds anything else (the pattern of the glint, an image the style names, a gradient) is left as it is. Render thread only.
 */
final class OutlineHullImages
{
    private final Map<String, Link> bones;
    private final List<Link> meshes;
    private final Link form;
    private final int base;
    private final int[] original = new int[2];
    /** Whether the first slot has the silhouette of the texture of the form, or the white image when it has none. */
    private boolean silhouettes;
    private Boolean transparent;
    private Link bound;

    private OutlineHullImages(Map<String, Link> bones, List<Link> meshes, Link form)
    {
        this.bones = bones;
        this.meshes = meshes;
        this.form = form;
        this.base = BBSModClient.getTextures().getTexture(form).id;
    }

    /** @return the images of the form that is being drawn, or {@code null} when all of it has the texture of the form, or it is not known */
    static OutlineHullImages current()
    {
        Map<String, Link> bones = OutlineBoneTextures.bones();
        List<Link> meshes = OutlineBoneTextures.meshes();
        Link form = OutlineBoneTextures.base();
        boolean own = !bones.isEmpty() || meshes.stream().anyMatch((image) -> image != null && !image.equals(form));

        return !own || form == null || BBSModClient.getTextures().getTexture(form) == null ? null : new OutlineHullImages(bones, meshes, form);
    }

    /** @return the image of a part of the hull, or {@code null} for the one of the form */
    Link of(int mesh, String bone)
    {
        Link image = bone == null ? null : this.bones.get(bone);

        if (image == null && !this.meshes.isEmpty())
        {
            image = this.meshes.get(mesh);
        }

        return image == null || image.equals(this.form) ? null : image;
    }

    /** @return whether some image has transparent texels, so the hull has to be cut by its silhouettes */
    boolean isTransparent()
    {
        if (this.transparent == null)
        {
            Stream<Link> images = Stream.concat(this.bones.values().stream(), this.meshes.stream()).filter(Objects::nonNull);

            this.transparent = Stream.concat(Stream.of(this.form), images).distinct().anyMatch((image) -> OutlineSilhouette.of(image) != 0);
        }

        return this.transparent;
    }

    /** Says what the first slot of the next draws has: the silhouette of an image (white with its alpha), or the image itself. */
    void setSilhouettes(boolean silhouettes)
    {
        this.silhouettes = silhouettes;
    }

    /** Remembers what the draw has bound. {@link #restore()} puts it back. */
    void begin()
    {
        this.original[0] = ShaderDrawScope.getShaderTexture(0);
        this.original[1] = ShaderDrawScope.getShaderTexture(1);
        this.bound = null;
    }

    /** @param image the one {@link #of} gave */
    void bind(Link image)
    {
        if (Objects.equals(image, this.bound))
        {
            return;
        }

        Texture texture = image == null ? null : BBSModClient.getTextures().getTexture(image);

        if (texture == null)
        {
            this.restore();

            return;
        }

        this.bound = image;

        if (this.silhouettes)
        {
            int silhouette = OutlineSilhouette.of(image);

            if (silhouette != 0)
            {
                ShaderDrawScope.setShaderTexture(0, silhouette);
            }
            else
            {
                ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
        }
        else if (this.original[0] == this.base)
        {
            ShaderDrawScope.setShaderTexture(0, texture.id);
        }

        if (this.original[1] == this.base)
        {
            ShaderDrawScope.setShaderTexture(1, texture.id);
        }

        GlintAlphaMask.cutBy(texture.id);
    }

    void restore()
    {
        this.bound = null;

        ShaderDrawScope.setShaderTexture(0, this.original[0]);
        ShaderDrawScope.setShaderTexture(1, this.original[1]);
        GlintAlphaMask.cutBy(0);
    }
}
