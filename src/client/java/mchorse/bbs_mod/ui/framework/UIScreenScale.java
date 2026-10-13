package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.Minecraft;

/** Owns the temporary BBS scale and restores the game's setting when the screen closes. */
public final class UIScreenScale
{
    private int originalScale;
    private boolean active;
    private boolean applying;

    public void open(Minecraft client)
    {
        this.originalScale = client.options.guiScale().get();
        this.active = true;

        if (!this.refresh(client))
        {
            client.resizeDisplay();
        }
    }

    public void close(Minecraft client)
    {
        if (this.active)
        {
            this.active = false;
            client.options.guiScale().set(this.originalScale);
            client.resizeDisplay();
        }
    }

    public boolean refresh(Minecraft client)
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

        if (client.options.guiScale().get() == scale)
        {
            return false;
        }

        this.applying = true;

        try
        {
            client.options.guiScale().set(scale);
            client.resizeDisplay();
        }
        finally
        {
            this.applying = false;
        }

        return true;
    }
}
