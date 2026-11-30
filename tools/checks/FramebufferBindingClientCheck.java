import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/** Exercises allocation on an Iris-reserved texture unit with a live GL context. */
public final class FramebufferBindingClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void checkMaskedClear()
    {
        try (RenderPassState state = new RenderPassState(true))
        {
            FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
            Framebuffer target = pool.get(64, 64);
            target.bind();
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._depthMask(true);
            GL11.glClearColor(1F, 0F, 1F, 1F);
            target.clear();
            GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {0F});
            pool.release(target);

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, state.read);
            GlStateManager._colorMask(false, false, false, false);
            GlStateManager._depthMask(false);
            FramebufferForm form = new FramebufferForm();
            form.width.set(64);
            form.height.set(64);
            new FramebufferFormRenderer(form).renderBodyParts(new FormRenderingContext()
                .set(null, new StubEntity(), new MatrixStack(), LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0F).inUI());

            target = pool.get(64, 64);

            try
            {
                target.bind();
                ByteBuffer pixel = BufferUtils.createByteBuffer(4);
                GL11.glReadPixels(0, 0, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);

                if (pixel.get(3) != 0)
                {
                    throw new AssertionError("Framebuffer clear retained old alpha when caller writes were disabled");
                }

                FloatBuffer depth = BufferUtils.createFloatBuffer(1);
                GL11.glReadPixels(0, 0, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);

                if (depth.get(0) < 0.999F)
                {
                    throw new AssertionError("Framebuffer clear retained old depth when caller writes were disabled");
                }
            }
            finally
            {
                pool.release(target);
            }
        }

        System.out.println("PASS: framebuffer clears stale contents when caller color/depth writes are disabled");
    }

    private static void checkPackScope(Texture sentinel)
    {
        int last = GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) - 1;
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + last);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._bindTexture(sentinel.id);
        int sampler = ShaderDrawScope.getShaderTexture(7);
        ShaderDrawScope.setShaderTexture(7, sentinel.id);

        try
        {
            try (RenderPassState state = new RenderPassState(true))
            {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 7);
                GlStateManager._bindTexture(0);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + last);
                GlStateManager._bindTexture(0);
                ShaderDrawScope.setShaderTexture(7, 0);
            }

            if (GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) != sentinel.id
                || ShaderDrawScope.getShaderTexture(7) != sentinel.id)
            {
                throw new AssertionError("Pack sampler or texture unit " + last + " was not restored");
            }

            System.out.println("PASS: pack scope preserves high texture units and Minecraft sampler cache");
        }
        finally
        {
            ShaderDrawScope.setShaderTexture(7, sampler);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + last);
            GlStateManager._bindTexture(previous);
        }
    }

    private static void check() throws Exception
    {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 7);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        Texture sentinel = new Texture();
        sentinel.setSize(4, 4);
        FramebufferPool pool = new FramebufferPool();
        int failures = 0;

        try
        {
            for (int size : new int[] {16, 16, 32})
            {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 7);
                GlStateManager._bindTexture(sentinel.id);
                Framebuffer target = pool.get(size, size);

                if (GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) != GL13.GL_TEXTURE0 + 7
                    || GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) != sentinel.id)
                {
                    failures++;
                    System.err.println("FAIL: pool allocation overwrote texture unit 7 (size=" + size + ")");
                }

                GlStateManager._bindTexture(sentinel.id);
                FramebufferEmission.begin(target);

                if (GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) != sentinel.id)
                {
                    failures++;
                    System.err.println("FAIL: PBR attachment allocation overwrote texture unit 7 (size=" + size + ")");
                }

                FramebufferEmission.end(target);
                pool.release(target);
            }

            if (failures != 0)
            {
                throw new AssertionError("Framebuffer allocation binding failures: " + failures);
            }

            checkPackScope(sentinel);
            checkMaskedClear();

            if (GL11.glGetError() != GL11.GL_NO_ERROR)
            {
                throw new AssertionError("OpenGL error during framebuffer allocation");
            }

            System.out.println("PASS: framebuffer allocation preserves Iris texture bindings (cold, reused, resized, PBR)");
        }
        finally
        {
            pool.delete();
            sentinel.delete();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 7);
            GlStateManager._bindTexture(previous);
            GlStateManager._activeTexture(active);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null)
            {
                return;
            }

            this.tested = true;

            try
            {
                ShaderProgram glint = BBSShaders.getEnchantGlint();
                if (glint == null || glint == ShaderProgram.INVALID)
                {
                    throw new AssertionError("Updated glint program did not compile");
                }
                System.out.println("PASS: updated glint vertex and fragment programs compile");
                check();
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
            }
            finally
            {
                client.scheduleStop();
            }
        }));
    }
}
