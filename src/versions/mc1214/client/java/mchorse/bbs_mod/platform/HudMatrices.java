package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

/** The matrices under the HUD that is drawn into a target of its own: it starts without the ones of the interface. */
public final class HudMatrices implements AutoCloseable
{
    private final PoseStack matrices;

    public HudMatrices(PoseStack matrices)
    {
        this.matrices = matrices;
        RenderSystem.getModelViewStack().pushMatrix().identity();

        if (matrices != null)
        {
            matrices.pushPose();
            matrices.setIdentity();
        }
    }

    @Override
    public void close()
    {
        if (this.matrices != null)
        {
            this.matrices.popPose();
        }

        RenderSystem.getModelViewStack().popMatrix();
    }
}
