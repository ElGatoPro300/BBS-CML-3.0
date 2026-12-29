import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;

/** The film capture must read the world target even when another pass left a different read binding. */
public final class FilmCaptureClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void check() throws Exception
    {
        Minecraft client = Minecraft.getInstance();
        RenderTarget previous = client.gameRenderer.mainRenderTarget;
        TextureTarget source = new TextureTarget("capture source", 64, 32, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        TextureTarget decoy = new TextureTarget("previous GUI", 64, 32, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        Texture captured = null;

        try (RenderPassState state = new RenderPassState())
        {
            GameCanvas.clear(source.getColorTexture(), 1F, 0F, 0F, 1F);
            GameCanvas.clear(decoy.getColorTexture(), 0F, 0F, 1F, 1F);
            Framebuffer.bindMinecraft(decoy);
            client.gameRenderer.mainRenderTarget = source;

            Class<?> type = Class.forName("mchorse.bbs_mod.client.BBSRenderingFramebuffer");
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object controller = constructor.newInstance();
            Field custom = type.getDeclaredField("customSize");
            custom.setAccessible(true);
            custom.setBoolean(controller, true);
            Method capture = type.getDeclaredMethod("onRenderBeforeScreen");
            capture.setAccessible(true);
            capture.invoke(controller);
            Method texture = type.getDeclaredMethod("getTexture");
            texture.setAccessible(true);
            captured = (Texture) texture.invoke(controller);

            if (Framebuffer.currentMinecraft() != decoy)
            {
                throw new AssertionError("Film capture changed the caller's target");
            }

            ByteBuffer pixels = GameCanvas.color(captured.getGpuTexture());

            if (captured.width != 64 || captured.height != 32 || Byte.toUnsignedInt(pixels.get(0)) < 250
                || Byte.toUnsignedInt(pixels.get(2)) > 5)
            {
                throw new AssertionError("Film capture copied the previous GUI instead of the world target");
            }

            System.out.println("PASS: film capture selects the world target, uses its size, and keeps the target of the caller");
        }
        finally
        {
            client.gameRenderer.mainRenderTarget = previous;
            if (captured != null) captured.delete();
            source.destroyBuffers();
            decoy.destroyBuffers();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw) ->
        {
            if (this.tested || client.gui.overlay() != null) return;
            this.tested = true;

            try
            {
                check();
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
            }
            finally
            {
                client.stop();
            }
        }));
    }
}
