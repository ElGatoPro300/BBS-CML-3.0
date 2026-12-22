package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.loaders.BlockbenchModelLoader;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.blockbench.BlockbenchAnimationReader;
import mchorse.bbs_mod.models.blockbench.BlockbenchConverter;
import mchorse.bbs_mod.models.blockbench.BlockbenchDocument;
import mchorse.bbs_mod.models.blockbench.BlockbenchModelReader;
import mchorse.bbs_mod.models.blockbench.BlockbenchWriter;
import mchorse.bbs_mod.models.editor.NativeModelTemplate;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/** Makes a native model beside the Blockbench project it is read from, which stays as it is. */
final class BlockbenchConversion
{
    private static final String TEXTURE = "model.png";
    private static final String MATERIALS = "textures";
    private static final String MATERIAL_TEXTURE = "default.png";

    /** Whether the model is the one of a project, with no native geometry to edit. */
    static boolean isNeeded(String id)
    {
        ModelInstance instance = BBSModClient.getModels().models.get(id);

        return instance != null && instance.blockbenchProject != null;
    }

    static void open(UIContext context, String id, Runnable converted)
    {
        UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(UIKeys.MODELS_BLOCKBENCH_CONVERT, UIKeys.MODELS_BLOCKBENCH_CONVERT_CONFIRM.format(NativeModelTemplate.FILE_NAME), (confirmed) ->
        {
            if (!confirmed)
            {
                return;
            }

            try
            {
                convert(id);
                context.notifySuccess(UIKeys.MODELS_BLOCKBENCH_CONVERTED.format(NativeModelTemplate.FILE_NAME));
                converted.run();
            }
            catch (Exception exception)
            {
                exception.printStackTrace();
                context.notifyError(UIKeys.GENERAL_ERROR);
            }
        }));
    }

    private static void convert(String id) throws IOException
    {
        ModelManager models = BBSModClient.getModels();
        ModelInstance instance = models.readModel(id);
        Link folder = id.contains(":") ? Link.create(id) : Link.assets(ModelManager.MODELS_PREFIX + id);
        File directory = BBSMod.getProvider().getFile(folder);

        if (instance == null || instance.blockbenchProject == null || directory == null || !directory.isDirectory())
        {
            throw new IOException("The model is not a Blockbench project in a folder that can be written: " + id);
        }

        File target = new File(directory, NativeModelTemplate.FILE_NAME);

        if (target.exists())
        {
            throw new IOException("The model already has native geometry: " + target);
        }

        BlockbenchDocument document;

        try (InputStream stream = models.provider.getAsset(instance.blockbenchProject))
        {
            document = BlockbenchDocument.read(stream.readAllBytes());
        }

        MolangParser parser = models.createParser();
        BlockbenchModelReader.Result result = BlockbenchModelReader.read(document, parser);
        Animations animations = new Animations(parser);

        BlockbenchAnimationReader.read(document, result.bones(), animations);

        Map<String, String> materials = writeTextures(directory, instance);
        MapType data = BlockbenchConverter.convert(result, animations, materials);

        /* The last one, since the model is read from it as soon as it is there */
        DataToString.write(target, data, true);
        models.forget(id);
    }

    /** @return the material of each part. Its image is the one in the folder with its name */
    private static Map<String, String> writeTextures(File directory, ModelInstance instance) throws IOException
    {
        Map<String, String> materials = new HashMap<>();
        Map<String, String> folders = new HashMap<>();

        if (instance.texture != null)
        {
            writeTexture(new File(directory, TEXTURE), instance.texture);
        }

        for (Map.Entry<String, String> entry : instance.materialNames.entrySet())
        {
            String name = entry.getValue();
            String folder = folders.get(name);

            if (folder == null)
            {
                folder = BlockbenchModelLoader.materialFolder(name);

                while (folders.containsValue(folder))
                {
                    folder += "_";
                }

                folders.put(name, folder);
                writeTexture(new File(new File(new File(directory, MATERIALS), folder), MATERIAL_TEXTURE), instance.materialTextures.get(entry.getKey()));
            }

            materials.put(entry.getKey(), folder);
        }

        return materials;
    }

    private static void writeTexture(File file, Link texture) throws IOException
    {
        if (file.exists())
        {
            return;
        }

        try
        {
            BlockbenchWriter.Image image = BlockbenchExport.readImage(texture, file.getName());
            File meta = new File(file.getPath() + ".mcmeta");

            Files.createDirectories(file.getParentFile().toPath());

            if (image.meta() != null && !meta.exists())
            {
                DataToString.write(meta, image.meta(), true);
            }

            Files.write(file.toPath(), image.png());
        }
        catch (IOException exception)
        {
            throw exception;
        }
        catch (Exception exception)
        {
            throw new IOException("Unable to read the texture " + texture, exception);
        }
    }

    private BlockbenchConversion()
    {}
}
