package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.LimbSkin;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.graphics.texture.tween.PaintedFaces;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.geometry.PaintedMatter;
import mchorse.bbs_mod.modifiers.geometry.PieceMatter;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.BoneTextures;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.resources.TextureOpacity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * What each limb of a cubic model is going to be drawn with, by the same rules as its draw ({@code CubicTextureRenderer}). When a pass could use one image or
 * another it gives both, as a face counts as seen when any of them shows it.
 */
final class LimbSkins
{
    private final ModelInstance model;
    private final Link base;
    private final Map<String, Link> bones;
    private final MaterialDrawSettings materials;
    /** Whether the groups keep the images of their materials: the form has not another one. */
    private final boolean original;
    private final int tint;
    /** Of each image, which most limbs share. */
    private final Map<Link, List<TextureOpacity>> images = new HashMap<>();

    /**
     * Some faces that show one image.
     *
     * @param bone the bone, or the group, whose image they show
     * @param faces asked for only when somebody wants the color
     * @param tint what it is multiplied by, packed RGB
     */
    record Painted(String bone, Supplier<PaintedFaces> faces, int tint)
    {}

    LimbSkins(ModelInstance model, ModelForm form, Pose pose)
    {
        this.model = model;
        this.base = form.texture.get() == null ? model.texture : form.texture.get();
        this.bones = BoneTextures.resolve(model.model, pose, model.materialOwners);
        this.materials = MaterialDrawSettings.capture(form);

        Link own = form.texture.getFoundation();

        this.original = own == null || own.equals(model.texture);
        this.tint = form.color.get().getRGBColor();
    }

    private Link imageOf(String bone)
    {
        Link image = this.bones.get(bone);
        Link material = image == null && this.original ? this.model.materialTextures.get(bone) : image;

        return material == null ? this.base : material;
    }

    /** @return a limb that is as full as its box and is painted as its faces are, or as the whole form when nothing is seen on them */
    PieceMatter matterOf(List<Painted> painted)
    {
        return new PaintedMatter(() ->
        {
            int[] colors = new int[painted.size()];
            float[] areas = new float[colors.length];

            for (int i = 0; i < colors.length; i++)
            {
                Painted part = painted.get(i);
                PaintedFaces faces = part.faces().get();

                colors[i] = AverageColors.faces(this.imageOf(part.bone()), faces, part.tint());
                areas[i] = faces.getArea();
            }

            int color = AverageColors.together(colors, areas);

            return AverageColors.tinted(color < 0 && this.base != null ? TextureTweenManager.get().getAverageColor(this.base) : color, this.tint);
        });
    }

    LimbSkin of(ModelGroup group)
    {
        /* The glint is cut by the texture of the form in every limb */
        List<Link> links = Stream.of(
            this.base, this.bones.get(group.id), this.materials.get(this.model.materialNames.getOrDefault(group.id, "")).texture(), this.model.materialTextures.get(group.id)
        ).filter(Objects::nonNull).distinct().toList();
        List<TextureOpacity> images = new ArrayList<>();

        for (Link link : links)
        {
            List<TextureOpacity> shown = this.images.computeIfAbsent(link, TextureTweenManager.get()::getOpacities);

            if (shown.isEmpty())
            {
                return LimbSkin.UNKNOWN;
            }

            images.addAll(shown);
        }

        return new LimbSkin(images);
    }
}
