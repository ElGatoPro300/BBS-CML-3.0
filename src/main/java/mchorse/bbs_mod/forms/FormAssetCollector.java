package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Pure domain utility that walks a {@link Form} tree (including nested {@link BodyPart}s)
 * to collect referenced model IDs, texture/MultiLink assets, leaf source files for
 * fingerprinting, and whether the form tree can safely use a static cached UI thumbnail.
 */
public final class FormAssetCollector
{
    public record FormAssets(Set<String> modelIds, Set<Link> textureLinks, Set<Link> sourceLinks, Set<String> structureIds)
    {}

    private FormAssetCollector()
    {}

    public static FormAssets collect(Form form)
    {
        if (form == null)
        {
            return new FormAssets(Set.of(), Set.of(), Set.of(), Set.of());
        }

        Set<String> modelIds = new LinkedHashSet<>();
        Set<Link> textureLinks = new LinkedHashSet<>();
        Set<Link> sourceLinks = new LinkedHashSet<>();
        Set<String> structureIds = new LinkedHashSet<>();
        Set<Form> visited = Collections.newSetFromMap(new IdentityHashMap<>());

        collectForm(form, modelIds, textureLinks, sourceLinks, structureIds, visited);

        return new FormAssets(modelIds, textureLinks, sourceLinks, structureIds);
    }

    public static FormAssets collectAll(Collection<Form> forms)
    {
        if (forms == null || forms.isEmpty())
        {
            return new FormAssets(Set.of(), Set.of(), Set.of(), Set.of());
        }

        Set<String> modelIds = new LinkedHashSet<>();
        Set<Link> textureLinks = new LinkedHashSet<>();
        Set<Link> sourceLinks = new LinkedHashSet<>();
        Set<String> structureIds = new LinkedHashSet<>();
        Set<Form> visited = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Form form : forms)
        {
            collectForm(form, modelIds, textureLinks, sourceLinks, structureIds, visited);
        }

        return new FormAssets(modelIds, textureLinks, sourceLinks, structureIds);
    }

    public static boolean isStaticPreviewCacheable(Form form)
    {
        if (form == null)
        {
            return false;
        }

        Set<Form> visited = Collections.newSetFromMap(new IdentityHashMap<>());

        return isCacheableRecursive(form, visited);
    }

    private static boolean isCacheableRecursive(Form form, Set<Form> visited)
    {
        if (form == null || !visited.add(form))
        {
            return true;
        }

        if (form instanceof ParticleForm
            || form instanceof VanillaParticleForm
            || form instanceof VideoForm
            || form instanceof FramebufferForm
            || form instanceof TrailForm
            || form instanceof FluidForm)
        {
            return false;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (!isCacheableRecursive(part.getForm(), visited))
            {
                return false;
            }
        }

        return true;
    }

    private static void collectForm(
        Form form,
        Set<String> modelIds,
        Set<Link> textureLinks,
        Set<Link> sourceLinks,
        Set<String> structureIds,
        Set<Form> visited
    )
    {
        if (form == null || !visited.add(form))
        {
            return;
        }

        if (form instanceof ModelForm modelForm)
        {
            String modelId = modelForm.model.get();

            if (modelForm.hasModelFiles() && modelId != null && !modelId.isBlank())
            {
                modelIds.add(modelId);
            }

            addTexture(modelForm.texture.get(), textureLinks, sourceLinks);

            for (BaseValue value : modelForm.materials.getAll())
            {
                if (value instanceof FormMaterial material)
                {
                    addTexture(material.texture.get(), textureLinks, sourceLinks);
                }
            }
        }
        else if (form instanceof BillboardForm billboard)
        {
            addTexture(billboard.texture.get(), textureLinks, sourceLinks);
        }
        else if (form instanceof ExtrudedForm extruded)
        {
            addTexture(extruded.texture.get(), textureLinks, sourceLinks);
        }
        else if (form instanceof PathForm path && path.hasShape())
        {
            addTexture(path.texture.get(), textureLinks, sourceLinks);
        }
        else if (form instanceof StructureForm structureForm)
        {
            String structure = structureForm.structure.get();

            if (structure != null && !structure.isBlank())
            {
                structureIds.add(structure);
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            collectForm(part.getForm(), modelIds, textureLinks, sourceLinks, structureIds, visited);
        }
    }

    private static void addTexture(Link link, Set<Link> textureLinks, Set<Link> sourceLinks)
    {
        if (link == null)
        {
            return;
        }

        textureLinks.add(link);
        collectSourceLinks(link, sourceLinks);
    }

    public static void collectSourceLinks(Link link, Set<Link> sourceLinks)
    {
        if (link == null)
        {
            return;
        }

        if (link instanceof MultiLink multi)
        {
            for (FilteredLink child : multi.children)
            {
                if (child != null && child.path != null)
                {
                    collectSourceLinks(child.path, sourceLinks);
                }
            }
        }
        else
        {
            sourceLinks.add(link);
        }
    }
}
