package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.blockbench.BlockbenchWriter;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageFolderOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Saves a model as a Blockbench project. It goes to the export folder: beside the model it could be the project the
 * author made it from.
 */
final class BlockbenchExport
{
    private static final String FOLDER = "models";
    private static final String SUFFIX = ".bbmodel";
    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();

    private final UIContext context;
    private final String id;
    private final File target;
    private final List<BlockbenchWriter.Image> images = new ArrayList<>();
    private final Map<Link, Integer> indices = new HashMap<>();

    static void open(UIContext context, String id)
    {
        BlockbenchExport export = new BlockbenchExport(context, id);

        if (!export.target.exists())
        {
            export.write();

            return;
        }

        UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(UIKeys.MODELS_BLOCKBENCH_EXPORT, UIKeys.MODELS_BLOCKBENCH_OVERWRITE.format(export.target.getName()), (confirmed) ->
        {
            if (confirmed)
            {
                export.write();
            }
        }));
    }

    private BlockbenchExport(UIContext context, String id)
    {
        this.context = context;
        this.id = id;
        this.target = new File(new File(BBSMod.getExportFolder(), FOLDER), id.replace(':', '_') + SUFFIX);
    }

    private void write()
    {
        try
        {
            /* The model as its files say it, since the one in use has poses and settings over it */
            ModelInstance instance = BBSModClient.getModels().readModel(this.id);

            if (instance == null || !(instance.model instanceof Model model))
            {
                this.context.notifyError(UIKeys.MODELS_BLOCKBENCH_UNSUPPORTED);

                return;
            }

            String name = StringUtils.fileName(this.id);
            Map<String, Integer> textures = this.collectImages(instance, model);
            BlockbenchWriter.Result result = BlockbenchWriter.write(new BlockbenchWriter.Source(name, model, instance.animations, this.images, textures, instance.materialOwners));

            Files.createDirectories(this.target.getParentFile().toPath());
            Files.writeString(this.target.toPath(), GSON.toJson(result.project()));

            int changed = result.sampled() + result.approximated();
            IKey message = changed == 0
                ? UIKeys.MODELS_BLOCKBENCH_EXPORTED.format(this.target.getName())
                : UIKeys.MODELS_BLOCKBENCH_EXPORTED_CHANGED.format(this.target.getName(), changed);

            UIOverlay.addOverlay(this.context, new UIMessageFolderOverlayPanel(UIKeys.MODELS_BLOCKBENCH_EXPORT, message, this.target.getParentFile()));
        }
        catch (IOException | RuntimeException exception)
        {
            exception.printStackTrace();
            this.context.notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    /** @return the image of each part that has another texture than the model */
    private Map<String, Integer> collectImages(ModelInstance instance, Model model)
    {
        Map<String, Integer> textures = new HashMap<>();

        if (instance.texture != null)
        {
            this.addImage(instance.texture);
        }

        for (ModelGroup group : model.getAllGroups())
        {
            Link texture = instance.materialTextures.get(group.id);
            int index = texture == null ? -1 : this.addImage(texture);

            if (index >= 0)
            {
                textures.put(group.id, index);
            }
        }

        return textures;
    }

    /** @return its place among the images, or -1 when it cannot be read */
    private int addImage(Link link)
    {
        Integer known = this.indices.get(link);

        if (known != null)
        {
            return known;
        }

        int index = -1;

        try
        {
            this.images.add(readImage(link, imageName(link, this.images.size())));
            index = this.images.size() - 1;
        }
        catch (Exception exception)
        {
            System.err.println("Unable to export the texture " + link + ": " + exception.getMessage());
        }

        this.indices.put(link, index);

        return index;
    }

    static BlockbenchWriter.Image readImage(Link link, String name) throws Exception
    {
        Pixels pixels = BBSModClient.getTextures().getPixels(link);

        if (pixels == null)
        {
            throw new IOException("The image cannot be read: " + link);
        }

        try
        {
            return new BlockbenchWriter.Image(name, new PNGEncoder().encode(pixels), pixels.width, pixels.height, readMeta(link));
        }
        finally
        {
            pixels.delete();
        }
    }

    private static MapType readMeta(Link link)
    {
        try (InputStream stream = BBSMod.getProvider().getAsset(new Link(link.source, link.path + ".mcmeta")))
        {
            MapType meta = DataToString.mapFromString(IOUtils.readText(stream));

            return meta != null && meta.has("animation") ? meta : null;
        }
        catch (Exception exception)
        {
            /* Most of the images have none */
            return null;
        }
    }

    /** The images that were inside of a model file are all called the same in the cache. */
    private static String imageName(Link link, int index)
    {
        String name = StringUtils.fileName(link.path);

        return index == 0 ? name : index + "_" + name;
    }
}
