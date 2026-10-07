package mchorse.bbs_mod.api.adapter;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;

/** Fabric metadata is the single source of truth for distribution identity. */
public final class BBSRuntimeMetadata
{
    private BBSRuntimeMetadata()
    {}

    public static String getForkId()
    {
        return FabricLoader.getInstance().getModContainer("bbs").map(container ->
        {
            CustomValue value = container.getMetadata().getCustomValue("bbs:fork_id");

            if (value != null && value.getType() == CustomValue.CvType.STRING)
            {
                String id = value.getAsString().strip();

                if (!id.isEmpty())
                {
                    return id;
                }
            }

            return "unknown";
        }).orElse("unknown");
    }
}
