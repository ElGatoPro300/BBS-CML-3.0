package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.OS;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

import org.lwjgl.opengl.GL30;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

public class UIUtils
{
    /**
     * Open web link (in default web browser)
     */
    public static boolean openWebLink(String address)
    {
        if (OS.CURRENT == OS.WINDOWS)
        {
            return runSysCommand("rundll32", "url.dll,FileProtocolHandler", address);
        }
        else if (OS.CURRENT == OS.MACOS)
        {
            return runSysCommand("open", address);
        }

        return runSysCommand("kde-open", address)
            || runSysCommand("gnome-open", address)
            || runSysCommand("xdg-open", address);
    }

    /**
     * Open a folder (in default file browser)
     */
    public static boolean openFolder(File folder)
    {
        try
        {
            String path = folder.getAbsolutePath();

            if (OS.CURRENT == OS.WINDOWS)
            {
                return runSysCommand("explorer", path);
            }
            else if (OS.CURRENT == OS.MACOS)
            {
                return runSysCommand("open", path);
            }

            return runSysCommand("kde-open", path)
                || runSysCommand("gnome-open", path)
                || runSysCommand("xdg-open", path);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return false;
    }

    private static boolean runSysCommand(String... command)
    {
        try
        {
            Process p = Runtime.getRuntime().exec(command);

            if (p == null)
            {
                return false;
            }

            try
            {
                return p.exitValue() == 0;
            }
            catch (IllegalThreadStateException e)
            {
                return true;
            }
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return false;
        }
    }

    public static int[] currentViewport()
    {
        int[] viewport = new int[4];

        if (GlState.isOpenGl())
        {
            GL30.glGetIntegerv(GL30.GL_VIEWPORT, viewport);
        }
        else if (GlState.hasViewport())
        {
            return GlState.getViewport();
        }
        else
        {
            Minecraft mc = Minecraft.getInstance();

            viewport[2] = mc.getWindow().getWidth();
            viewport[3] = mc.getWindow().getHeight();
        }

        return viewport;
    }

    public static void restoreViewport(int[] viewport)
    {
        if (viewport == null)
        {
            return;
        }

        GlState._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    public static int[] viewportArea(Area area)
    {
        Minecraft mc = Minecraft.getInstance();
        float scale = (float) mc.getWindow().getGuiScale();

        int vx = Math.round(area.x * scale);
        int vy = Math.round(mc.getWindow().getHeight() - (area.y + area.h) * scale);
        int vw = Math.round(area.w * scale);
        int vh = Math.round(area.h * scale);

        GlState._viewport(vx, vy, vw, vh);

        return new int[] {vx, vy, vw, vh};
    }

    /**
     * Same GL viewport mapping as {@code UIModelRenderer#setupViewport} / 2.2
     * {@code Gizmo#renderInterface}: window→menu ratio × {@link BBSModClient#getOriginalFramebufferScale()}.
     * Use for world-preview gizmo overlays so film/model-block match form-preview on-screen size.
     * {@link #viewportArea(Area)} only applies GUI {@code scaleFactor} and undersizes overlays ~2× on HiDPI.
     */
    public static int[] viewportAreaModelPreview(Area area, int menuWidth, int menuHeight)
    {
        Minecraft mc = Minecraft.getInstance();
        int menuW = Math.max(1, menuWidth);
        int menuH = Math.max(1, menuHeight);
        float rx = (float) Math.round(mc.getWindow().getScreenWidth() / (double) menuW);
        float ry = (float) Math.round(mc.getWindow().getScreenHeight() / (double) menuH);
        float size = BBSModClient.getOriginalFramebufferScale();

        int vx = (int) (area.x * rx);
        int vy = (int) (mc.getWindow().getScreenHeight() - (area.y + area.h) * ry);
        int vw = (int) (area.w * rx);
        int vh = (int) (area.h * ry);
        int fbx = (int) (vx * size);
        int fby = (int) (vy * size);
        int fbw = (int) (vw * size);
        int fbh = (int) (vh * size);

        GlState._viewport(fbx, fby, fbw, fbh);

        return new int[] {fbx, fby, fbw, fbh};
    }

    public static void setEnabledDeep(UIElement container, boolean enabled)
    {
        for (UIElement element : container.getChildren(UIElement.class, new ArrayList<>(), false))
        {
            element.setEnabled(enabled);
        }
    }

    public static void playClick()
    {
        playClick(1F);
    }

    public static void playClick(float pitch)
    {
        if (BBSSettings.clickSound.get())
        {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(BBSMod.CLICK), pitch, 1F));
        }
        else
        {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch, 1F));
        }
    }
}
