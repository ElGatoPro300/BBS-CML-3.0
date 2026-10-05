package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.MinecraftClient;

/** Owns the temporary BBS scale and restores the game's setting when the screen closes. */
public final class UIScreenScale
{
    private int originalScale;
    private boolean active;
    private boolean applying;

    public void open(MinecraftClient client)
    {
        this.originalScale = client.options.getGuiScale().getValue();
        this.active = true;

        if (!this.refresh(client))
        {
            client.onResolutionChanged();
        }
    }

    public void close(MinecraftClient client)
    {
        if (this.active)
        {
            this.active = false;
            client.options.getGuiScale().setValue(this.originalScale);
            client.onResolutionChanged();
        }
    }

    public boolean refresh(MinecraftClient client)
    {
        if (!this.active || this.applying || BBSRendering.canReplaceFramebuffer())
        {
            return false;
        }

        int scale = BBSSettings.userIntefaceScale.get();

        if (scale == 0)
        {
            scale = this.originalScale;
        }

        if (client.options.getGuiScale().getValue() == scale)
        {
            return false;
        }

        this.applying = true;

        try
        {
            client.options.getGuiScale().setValue(scale);
            client.onResolutionChanged();
        }
        finally
        {
            this.applying = false;
        }

        return true;
    }
}
