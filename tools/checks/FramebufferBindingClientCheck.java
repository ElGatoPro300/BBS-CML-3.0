import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.texture.OverlayTexture;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import java.nio.ByteBuffer;

/** Checks that allocating and filling framebuffers leaves the textures, the target and the writes of the caller as they were. */
public final class FramebufferBindingClientCheck implements BBSAddonMod
{
    /** The last texture slot: the fill of a framebuffer form uses others. */
    private static final int SLOT = 7;

    private boolean tested;

    private static void checkMaskedClear()
    {
        try (RenderPassState state = new RenderPassState())
        {
            FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
            Framebuffer target = pool.get(64, 64);
            GameCanvas.clear(target.getMainTexture().getGpuTexture(), 1F, 0F, 1F, 1F);
            GameCanvas.clearDepth(target.getDepthTexture(), DepthConvention.NEAREST);
            pool.release(target);
            state.restoreTarget();

            FramebufferForm form = new FramebufferForm();
            form.width.set(64);
            form.height.set(64);

            try (GlState.WriteScope writes = GlState.overrideWrites(false, false))
            {
                new FramebufferFormRenderer(form).renderBodyParts(new FormRenderingContext()
                .set(null, new StubEntity(), new PoseStack(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0F).inUI());
            }

            target = pool.get(64, 64);

            try
            {
                ByteBuffer pixel = GameCanvas.color(target.getMainTexture().getGpuTexture());

                if (pixel.get(3) != 0)
                {
                    throw new AssertionError("Framebuffer clear retained old alpha when caller writes were disabled");
                }

                if (GameCanvas.depth(target.getDepthTexture())[0] != (float) DepthConvention.FARTHEST)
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
        int previous = ShaderDrawScope.getShaderTexture(SLOT);

        ShaderDrawScope.setShaderTexture(SLOT, sentinel.id);

        try
        {
            try (RenderPassState state = new RenderPassState())
            {
                ShaderDrawScope.setShaderTexture(SLOT, 0);
            }

            if (ShaderDrawScope.getShaderTexture(SLOT) != sentinel.id)
            {
                throw new AssertionError("The texture of slot " + SLOT + " was not restored");
            }

            System.out.println("PASS: pack scope restores the textures of the caller");
        }
        finally
        {
            ShaderDrawScope.setShaderTexture(SLOT, previous);
        }
    }

    private static void check() throws Exception
    {
        int previous = ShaderDrawScope.getShaderTexture(SLOT);
        Framebuffer bound = Framebuffer.current();
        RenderTarget boundGame = Framebuffer.currentMinecraft();
        Texture sentinel = new Texture();
        sentinel.setSize(4, 4);
        FramebufferPool pool = new FramebufferPool();
        int failures = 0;

        try
        {
            for (int size : new int[] {16, 16, 32})
            {
                ShaderDrawScope.setShaderTexture(SLOT, sentinel.id);
                Framebuffer target = pool.get(size, size);

                if (ShaderDrawScope.getShaderTexture(SLOT) != sentinel.id || Framebuffer.current() != bound || Framebuffer.currentMinecraft() != boundGame)
                {
                    failures++;
                    System.err.println("FAIL: pool allocation changed the textures or the target of the caller (size=" + size + ")");
                }

                FramebufferEmission.begin(target);

                if (ShaderDrawScope.getShaderTexture(SLOT) != sentinel.id)
                {
                    failures++;
                    System.err.println("FAIL: PBR attachment allocation overwrote the texture of the caller (size=" + size + ")");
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

            System.out.println("PASS: framebuffer allocation preserves the textures and the target of the caller (cold, reused, resized, PBR)");
        }
        finally
        {
            pool.delete();
            sentinel.delete();
            ShaderDrawScope.setShaderTexture(SLOT, previous);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw) ->
        {
            if (this.tested || client.gui.overlay() != null)
            {
                return;
            }

            this.tested = true;

            try
            {
                RenderPipeline glint = BBSShaders.getEnchantGlint();
                if (glint == null || RenderSystem.getCompiledPipelineNullable(glint, RenderPassLayouts.COLOR_DEPTH.subpass(0)) == null)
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
                client.stop();
            }
        }));
    }
}
