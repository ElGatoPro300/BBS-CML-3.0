package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.modifiers.LimitRotationMigration;
import mchorse.bbs_mod.ui.UIKeys;

/** The names of the folders as they are shown: what the author typed as it is, and the one that the migration of the old limits makes, translated. */
public final class ModifierFolderNames
{
    private ModifierFolderNames()
    {}

    public static String getLabel(String folder)
    {
        return folder.equals(LimitRotationMigration.FOLDER) ? UIKeys.FORMS_EDITORS_MODEL_CONSTRAINTS_LIMITS.get() : folder;
    }
}
