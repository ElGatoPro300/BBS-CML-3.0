package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class FormMigrator
{
    private FormMigrator()
    {}

    public static MapType migrateForm(MapType form, MigrationContext context)
    {
        if (form == null)
        {
            return null;
        }

        MapType migrated = form.copy().asMap();
        String type = migrated.getString("id", "");

        if (!type.isEmpty() && !type.contains(":"))
        {
            migrated.putString("id", "bbs:" + type);
        }

        LightingMigrator.form(migrated, context);
        SurfaceEffectsMigrator.migrate(migrated, context);
        PoseTransformMigrator.form(migrated, context);
        VideoFormMigrator.migrate(migrated, context);
        BlockRepeatMigrator.form(migrated, context);
        if (migrated.get("anchor") instanceof MapType anchor)
        {
            String path = context.getPath();
            context.path(path + ".anchor");
            AnchorMigrator.migrate(anchor, context);
            context.path(path);
        }

        if (migrated.has("bodyParts") && migrated.getMap("bodyParts").has("parts"))
        {
            migrated.put("parts", migrated.getMap("bodyParts").get("parts").copy());
            migrated.remove("bodyParts");
        }

        if (migrated.has("parts") && migrated.get("parts") instanceof ListType partsList)
        {
            int index = 0;
            String path = context.getPath();
            for (BaseType part : partsList)
            {
                if (part instanceof MapType partMap)
                {
                    if (partMap.has("form") && partMap.get("form") instanceof MapType subForm)
                    {
                        context.path(path + ".parts[" + index + "].form");
                        partMap.put("form", migrateForm(subForm, context));
                    }
                }
                index++;
            }
            context.path(path);
        }

        context.addForm();

        return migrated;
    }

    public static MapType owner(MapType root, String prefix)
    {
        MapType current = root;
        for (String part : prefix.split("/"))
        {
            if (part.isEmpty()) continue;
            try
            {
                ListType parts = current.has("bodyParts") ? current.getMap("bodyParts").getList("parts") : current.getList("parts");
                int index = Integer.parseInt(part);
                if (index < 0 || index >= parts.size()) return new MapType();
                current = parts.get(index).asMap().getMap("form");
            }
            catch (NumberFormatException exception)
            {
                return new MapType();
            }
        }
        return current;
    }
}
