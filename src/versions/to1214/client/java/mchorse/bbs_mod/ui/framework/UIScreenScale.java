package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;

/** Owns the temporary BBS scale (including fractional factors) and restores the game's scale when the screen closes. */
public final class UIScreenScale
{
    public static final double MIN_SCALE = 0.5D;
    public static final double MAX_SCALE = 4D;
    private static final double EPSILON = 1E-4D;

    private double override;
    private boolean active;
    private boolean applying;

    /** Resolves a configured {@code ui_scale} into a safe factor, or {@code 0} for Auto (game default). */
    /** How many pixels a unit of the interface takes now. */
    public static double activeScale()
    {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    public static double resolve(float configured)
    {
        if (configured <= 0F)
        {
            return 0D;
        }

        return MathUtils.clamp(configured, MIN_SCALE, MAX_SCALE);
    }

    /** Returns {@code true} when the active window GUI scale is non-integer (e.g. 1.25, 1.5, 1.75). */
    public static boolean isFractional()
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.getWindow() == null)
        {
            return false;
        }

        double scale = client.getWindow().getGuiScale();

        return Math.abs(scale - Math.rint(scale)) >= EPSILON;
    }

    /** Returns the active fractional override for {@code Window.setScaleFactor}, or {@code 0} when inactive/Auto. */
    public double getOverride()
    {
        if (!this.active || BBSRendering.canReplaceFramebuffer())
        {
            return 0D;
        }

        return this.override;
    }

    public void open(Minecraft client)
    {
        this.active = true;
        this.override = resolve(BBSSettings.userIntefaceScale.get());

        this.applyResolution(client);
    }

    public void close(Minecraft client)
    {
        if (this.active)
        {
            this.active = false;
            this.override = 0D;
            this.applyResolution(client);
        }
    }

    public boolean refresh(Minecraft client)
    {
        if (!this.active || this.applying || BBSRendering.canReplaceFramebuffer())
        {
            return false;
        }

        double target = resolve(BBSSettings.userIntefaceScale.get());
        boolean overrideChanged = Math.abs(this.override - target) >= EPSILON;
        boolean windowDrifted = target > 0D && Math.abs(client.getWindow().getGuiScale() - target) >= EPSILON;

        if (!overrideChanged && !windowDrifted)
        {
            return false;
        }

        this.override = target;
        this.applyResolution(client);

        return true;
    }

    private void applyResolution(Minecraft client)
    {
        this.applying = true;

        try
        {
            client.resizeDisplay();
        }
        finally
        {
            this.applying = false;
        }
    }
}
