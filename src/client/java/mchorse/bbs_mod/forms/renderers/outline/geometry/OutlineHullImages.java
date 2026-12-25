package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The image each part of the hull of a skinned model ({@link OutlineBobjHull}) is drawn with: the one its bone has, or the one its mesh is drawn with when the model is an imported scene, which has
 * a material for each mesh. It takes the place of the texture of the form wherever a draw has it: the image the outline is cut and painted by, its silhouette, and the mask of the glint. A slot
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
        boolean own = meshes.isEmpty() ? !bones.isEmpty() : meshes.stream().anyMatch((image) -> image != null && !image.equals(form));

        return !own || form == null || BBSModClient.getTextures().getTexture(form) == null ? null : new OutlineHullImages(bones, meshes, form);
    }

    /** @return the image of a part of the hull, or {@code null} for the one of the form */
    Link of(int mesh, String bone)
    {
        /* The texture a bone gives to a scene is already in the one of the mesh: the body gives it to whole meshes */
        Link image = this.meshes.isEmpty() ? bone == null ? null : this.bones.get(bone) : this.meshes.get(mesh);

        return image == null || image.equals(this.form) ? null : image;
    }

    /** @return whether some image has transparent texels, so the hull has to be cut by its silhouettes */
    boolean isTransparent()
    {
        if (this.transparent == null)
        {
            Stream<Link> images = this.meshes.isEmpty() ? this.bones.values().stream() : this.meshes.stream().filter(Objects::nonNull);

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
        this.original[0] = RenderSystem.getShaderTexture(0);
        this.original[1] = RenderSystem.getShaderTexture(1);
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
                RenderSystem.setShaderTexture(0, silhouette);
            }
            else
            {
                RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
        }
        else if (this.original[0] == this.base)
        {
            RenderSystem.setShaderTexture(0, texture.id);
        }

        if (this.original[1] == this.base)
        {
            RenderSystem.setShaderTexture(1, texture.id);
        }

        GlintAlphaMask.cutBy(texture.id);
    }

    void restore()
    {
        this.bound = null;

        RenderSystem.setShaderTexture(0, this.original[0]);
        RenderSystem.setShaderTexture(1, this.original[1]);
        GlintAlphaMask.cutBy(0);
    }
}
