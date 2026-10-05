package example.bbs;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;

/** Detects forks without linking to a fork-specific BBS API method. */
public final class ForkDetection
{
    private ForkDetection()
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
