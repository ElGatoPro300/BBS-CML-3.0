package mchorse.bbs_mod.importers;

import mchorse.bbs_mod.importers.types.AssetCopyImporter;
import mchorse.bbs_mod.importers.types.FilmProjectImporter;
import mchorse.bbs_mod.importers.types.GIFImporter;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.importers.types.MineimatorParticleImporter;
import mchorse.bbs_mod.importers.types.MineimatorProjectImporter;
import mchorse.bbs_mod.importers.types.OldSkinImporter;
import mchorse.bbs_mod.importers.types.SceneImporter;
import mchorse.bbs_mod.importers.types.ToPNGImporter;
import mchorse.bbs_mod.importers.types.ToWAVImporter;
import mchorse.bbs_mod.importers.types.WAVImporter;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry for file importers that are being dragged into the folder.
 */
public class Importers
{
    private final static List<IImporter> importers = new ArrayList<>();

    static
    {
        importers.add(new FilmProjectImporter());
        importers.add(new MineimatorProjectImporter());
        importers.add(new MineimatorParticleImporter());
        importers.add(new SceneImporter());
        importers.add(new AssetCopyImporter(UIKeys.VIDEO_SETTINGS_TITLE, "video", ".mp4", ".mov", ".mkv", ".webm", ".avi", ".m4v"));
        importers.add(new ToPNGImporter(UIKeys.IMPORTER_WEBP, ".webp"));
        importers.add(new ToWAVImporter(UIKeys.IMPORTER_MPEG, ".mp3"));
        importers.add(new ToWAVImporter(UIKeys.IMPORTER_FLAC, ".flac"));
        importers.add(new ToWAVImporter(UIKeys.IMPORTER_AIFF, ".aiff"));
        importers.add(new ToWAVImporter(UIKeys.IMPORTER_OGG, ".ogg"));
        importers.add(new GIFImporter());
        importers.add(new OldSkinImporter());
        importers.add(new AssetCopyImporter(UIKeys.IMPORTER_PNG, "textures", ".png", ".jpg", ".jpeg", ".bmp", ".tga", ".pnm", ".ppm", ".pgm"));
        importers.add(new AssetCopyImporter(UIKeys.FORMS_EDITORS_LABEL_FONT, "fonts", ".ttf", ".otf"));
        importers.add(new AssetCopyImporter(UIKeys.FORMS_EDITORS_STRUCTURE_TITLE, "structures", ".nbt", ".schem", ".schematic", ".litematic"));
        importers.add(new AssetCopyImporter(UIKeys.FORMS_CATEGORIES_MODELS, "models", ".bbmodel", ".obj", ".bobj", ".mimodel", ".miobject"));
        importers.add(new WAVImporter());
    }

    public static void register(IImporter importer)
    {
        if (importer != null)
        {
            importers.add(importer);
        }
    }

    public static List<IImporter> getImporters()
    {
        return Collections.unmodifiableList(importers);
    }
}
