package mchorse.bbs_mod.storage;

import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.io.File;

/** Instance-local bootstrap module. Never routed through the library preferences. */
public final class StorageConnection
{
    public final Settings settings;
    public final ValueString library;

    public StorageConnection(File file)
    {
        SettingsBuilder builder = new SettingsBuilder(Icons.FOLDER, "storage", file);
        builder.category("library");
        this.library = builder.getString("path", "");
        this.settings = builder.getConfig();
    }
}
