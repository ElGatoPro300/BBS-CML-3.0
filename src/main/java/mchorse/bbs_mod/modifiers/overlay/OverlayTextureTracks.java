package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * The keyed tracks of a Texture Overlay. A track is named by the canonical {@link LimbTarget} id of a form ({@code self},
 * {@code bp/3/self}) for its texture, and by that id followed by the key of a material ({@code self/<material>}) for the texture
 * of a material of a model form. The Form scope and the Limb scope read the same tracks; the scope only decides which of them act.
 */
public final class OverlayTextureTracks
{
    private static final String SEPARATOR = "/";

    /**
     * What a track id stands for.
     *
     * @param formId   the id of the form ({@code self} below its chain of body parts)
     * @param chain    the chain prefix of the form below the owner ({@code ""} for the owner)
     * @param material the key of the material, or an empty string for the texture of the form itself
     */
    public record Target(String formId, String chain, String material)
    {
    }

    private OverlayTextureTracks()
    {
    }

    /** The id of the track of a material of the form {@code formId}. */
    public static String materialId(String formId, String material)
    {
        return formId + SEPARATOR + ValueMaterials.key(material);
    }

    /** @return what the track id stands for, or {@code null} when it is not one */
    public static Target parse(String id)
    {
        if (isFormId(id))
        {
            return target(id, "");
        }

        int slash = id == null ? -1 : id.lastIndexOf(SEPARATOR);

        if (slash <= 0 || slash == id.length() - 1 || !isFormId(id.substring(0, slash)))
        {
            return null;
        }

        return target(id.substring(0, slash), id.substring(slash + 1));
    }

    /** The path of the track in the keys of the host. */
    public static String pathOf(String instanceId, ModifierKeyframeBank bank, String id)
    {
        return ModifierKeyframePaths.textureTrackPath(instanceId, bank, id);
    }

    /**
     * The image of a track at a tick.
     *
     * @return {@code null} when the layer lets what is below through: no keys, before the first key, or a key with no image
     */
    public static Link sample(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String path, float tick)
    {
        KeyframeChannel<?> channel = maps.get(path);

        if (channel == null || channel.isEmpty() || tick < channel.get(0).getTick())
        {
            return null;
        }

        return ModifierKeyframeResolver.resolveLink(context, maps, path, tick, null);
    }

    /** The form at the end of a chain prefix below the owner, or {@code null} when it no longer resolves. */
    public static Form formAt(Form root, String chain)
    {
        LimbTarget target = LimbTarget.parse(chain + LimbTarget.SELF_SEGMENT);

        if (target == null)
        {
            return null;
        }

        Form current = root;

        for (String uid : target.getChain())
        {
            BodyPart part = current == null ? null : current.parts.findByUid(uid);

            current = part == null ? null : part.getForm();
        }

        return current;
    }

    /** The texture value of a form, or {@code null} when the form has none. */
    public static ValueLink textureOf(Form form)
    {
        BaseValue value = form == null ? null : form.get("texture");

        return value instanceof ValueLink link ? link : null;
    }

    /**
     * The texture value a track writes. A material of a model form is made on demand, as the material tracks of a form make it.
     *
     * @return {@code null} when the form has no such texture
     */
    public static ValueLink valueOf(Form form, String material)
    {
        if (material.isEmpty())
        {
            return textureOf(form);
        }

        if (!(form instanceof ModelForm model))
        {
            return null;
        }

        if (model.materials.get(material) instanceof FormMaterial existing)
        {
            return existing.texture;
        }

        String name = decoded(material);

        return name == null ? null : model.materials.ensure(name).texture;
    }

    /** @return the name of the material of a key, or the key itself when it is not one */
    public static String materialName(String key)
    {
        String name = decoded(key);

        return name == null ? key : name;
    }

    /** @return the name a key encodes, or {@code null} for a key that is not one (a hand edited file) */
    private static String decoded(String key)
    {
        try
        {
            return ValueMaterials.name(key);
        }
        catch (IllegalArgumentException e)
        {
            return null;
        }
    }

    private static boolean isFormId(String id)
    {
        LimbTarget target = LimbTarget.parse(id);

        return target != null && target.isSelf();
    }

    private static Target target(String formId, String material)
    {
        return new Target(formId, formId.substring(0, formId.length() - LimbTarget.SELF_SEGMENT.length()), material);
    }
}
