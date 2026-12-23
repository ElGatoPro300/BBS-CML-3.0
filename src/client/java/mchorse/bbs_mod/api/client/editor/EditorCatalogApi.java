package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** What is installed and can be used in a film. The ids are the ones that the data of a film holds. Client thread only. */
@Experimental
public final class EditorCatalogApi
{
    public static List<String> getFormTypes()
    {
        return sort(BBSMod.getForms().getStringKeys());
    }

    public static List<String> getCameraClipTypes()
    {
        return sort(BBSMod.getFactoryCameraClips().getStringKeys());
    }

    public static List<String> getActionClipTypes()
    {
        return sort(BBSMod.getFactoryActionClips().getStringKeys());
    }

    public static List<String> getKeyframeTypes()
    {
        return sort(KeyframeFactories.FACTORIES.keySet());
    }

    public static List<String> getInterpolations()
    {
        return List.copyOf(Interpolations.MAP.keySet());
    }

    /** The ids of the installed models. It walks the folders of the assets: keep the result instead of asking every frame. */
    public static List<String> getModels()
    {
        FilmEditorApi.requireThread();

        return sort(BBSModClient.getModels().getAvailableKeys());
    }

    /**
     * @return the model, or null when it does not exist, cannot be loaded or is <b>still loading</b>: the first call asks
     * for it, so try again some ticks later while {@link #isModelPending(String)} says so
     */
    public static ModelDescription describeModel(String id)
    {
        FilmEditorApi.requireThread();

        ModelInstance instance = BBSModClient.getModels().getModel(id);
        IModel model = instance == null ? null : instance.getModel();

        if (model == null)
        {
            return null;
        }

        List<ModelDescription.Bone> bones = new ArrayList<>();

        for (String name : model.getGroupKeysInHierarchyOrder())
        {
            String parent = model.getParentGroupKey(name);

            bones.add(new ModelDescription.Bone(name, parent == null ? "" : parent));
        }

        List<String> animations = instance.getAnimations() == null
            ? List.of()
            : sort(instance.getAnimations().animations.keySet());

        return new ModelDescription(id, List.copyOf(bones), sort(model.getShapeKeys()), animations);
    }

    /** @return whether a model that was asked for has neither loaded nor failed yet */
    public static boolean isModelPending(String id)
    {
        FilmEditorApi.requireThread();

        return !BBSModClient.getModels().isLoadedOrFailed(id);
    }

    /** The bones of any form that has them, mobs included; empty while its model is loading. */
    public static List<String> getFormBones(Form form)
    {
        FilmEditorApi.requireThread();

        return List.copyOf(FormUtilsClient.getBones(form));
    }

    /** The properties of a form and of its body parts that a replay can animate, by the id of their channel. */
    public static List<String> getFormProperties(Form form)
    {
        FilmEditorApi.requireThread();

        return List.copyOf(FormUtils.collectPropertyPaths(form));
    }

    /**
     * The files below a folder of the assets, such as {@code textures} or {@code audio}, as links that a film can hold.
     *
     * @param folder relative to the assets; one that goes up with {@code ..} is refused
     */
    public static List<String> listAssets(String folder)
    {
        if (List.of(folder.replace('\\', '/').split("/")).contains(".."))
        {
            throw new IllegalArgumentException("Not a folder of the assets: " + folder);
        }

        List<String> links = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(folder), true))
        {
            if (!link.path.endsWith("/"))
            {
                links.add(link.toString());
            }
        }

        return sort(links);
    }

    private static List<String> sort(Collection<String> ids)
    {
        return ids == null ? List.of() : ids.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private EditorCatalogApi()
    {}
}
