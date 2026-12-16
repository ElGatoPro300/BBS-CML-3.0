package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.ui.film.views.SceneViewContext;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Extracts a {@link PoseStack} from Fabric 26.4's split level render contexts.
 */
public final class LevelRenderContexts
{
    private LevelRenderContexts()
    {}

    public static PoseStack poseStack(AbstractLevelRenderContext context)
    {
        if (context instanceof LevelSubmitContext submit)
        {
            return submit.poseStack();
        }

        if (context instanceof LevelRenderContextImpl impl)
        {
            return impl.poseStack();
        }

        if (context instanceof SceneViewContext view)
        {
            return view.poseStack();
        }

        return null;
    }
}
