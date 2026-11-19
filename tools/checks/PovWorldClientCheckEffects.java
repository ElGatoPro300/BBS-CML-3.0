import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.client.hud.HudSurfaceRenderer;
import mchorse.bbs_mod.client.hud.PovScreenEffectRenderer;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.film.pov.gui.PovGuiScope;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Native capture plus actual vanilla/Iris overlay, lightmap, fog and shader-uniform checks. */
public final class PovWorldClientCheckEffects
{
    private final Map<String, PovScreenEffectClip> cases = new LinkedHashMap<>();

    public void prepare(Replay target) throws Exception
    {
        this.capture();
        for (String type : PovScreenEffectClip.TYPES)
        {
            PovScreenEffectClip clip = new PovScreenEffectClip();
            clip.type.set(type);
            clip.duration.set(1000);
            clip.intensity.insert(0F, type.equals("underwater") ? 0.1F : 0.7F);
            clip.phase.insert(0F, 12F);
            clip.enabled.set(false);
            clip.layer.set(target.pov.actions.findFreeLayer(clip));
            target.pov.actions.addClip(clip);
            this.cases.put(type, clip);
        }
    }

    private void capture() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Map<Field, Object> renderer = new LinkedHashMap<>();
        for (String name : List.of("floatingItem", "floatingItemTimeLeft", "floatingItemWidth", "floatingItemHeight", "ticks"))
        {
            Field field = GameRenderer.class.getDeclaredField(name);
            field.setAccessible(true);
            renderer.put(field, field.get(client.gameRenderer));
        }
        PovGuiPlayer player = new PovGuiPlayer(client);
        player.setPosition(client.player.getX(), client.player.getY(), client.player.getZ());
        try (PovGuiScope scope = new PovGuiScope(player, false))
        {
            player.setFireTicks(200);
            player.setFrozenTicks(120);
            player.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 600));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 100));
            player.nauseaIntensity = 0.6F;
            client.gameRenderer.showFloatingItem(new ItemStack(Items.TOTEM_OF_UNDYING));
            Replay source = new Replay("effect-capture");
            source.pov.enabled.set(true);
            source.pov.recordChat.set(false);
            source.pov.recordToasts.set(false);
            source.pov.recordMenus.set(false);
            source.pov.recordGuis.set(false);
            PovCapture take = new PovCapture(source);
            take.capture(0);
            for (int i = 0; i < 12; i++) client.gameRenderer.tick();
            take.capture(12);
            player.setFireTicks(0);
            player.setFrozenTicks(0);
            player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setEffects(List.of());
            player.nauseaIntensity = 0F;
            client.gameRenderer.reset();
            take.capture(20);
            take.merge(source);
            List<PovScreenEffectClip> effects = source.pov.actions.getClips(PovScreenEffectClip.class);
            for (String type : List.of("fire", "frost", "pumpkin", "night_vision", "blindness", "nausea", "totem"))
            {
                PovScreenEffectClip clip = effects.stream().filter(effect -> effect.type.get().equals(type)).findFirst().orElseThrow();
                PovWorldClientCheck.require(clip.recorded.get() && clip.strength(0F) > 0F && clip.strength(20F) == 0F,
                    "Native effect interval did not start/close: " + type);
            }
            PovScreenEffectClip totem = effects.stream().filter(effect -> effect.type.get().equals("totem")).findFirst().orElseThrow();
            PovWorldClientCheck.require(totem.phase.interpolate(12F) == 12F && !totem.item.interpolate(12F).isEmpty(), "Native floating-item phase/item capture failed");
            source.pov.recordScreenEffects.set(false);
            PovCapture disabled = new PovCapture(source);
            disabled.capture(30);
            disabled.merge(source);
            PovWorldClientCheck.require(effects.size() == source.pov.actions.getClips(PovScreenEffectClip.class).size(), "Disabled effect capture changed saved intervals");
        }
        finally
        {
            for (Map.Entry<Field, Object> entry : renderer.entrySet()) entry.getKey().set(client.gameRenderer, entry.getValue());
        }
        System.out.println("PASS: actual native screen-effect capture, expiration, floating-item progress and selective recording");
    }

    public void steps(int tick, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (tick == 120 || tick == 198) this.surfaces(tick == 198);
        if (tick == 126 || tick == 188) this.cases.get("darkness").enabled.set(true);
        if (tick == 128 || tick == 190)
        {
            this.verifyNative("darkness", tick == 190);
            capture.save("effect-integrated-darkness" + (tick == 190 ? "-iris" : "-vanilla"));
        }
        if (tick == 129 || tick == 191) this.cases.get("darkness").enabled.set(false);
        int step = tick - (tick >= 200 ? 202 : 130);
        if (step < 0 || step > 15) return;
        String type = List.of("night_vision", "blindness", "nausea", "fire").get(step / 4);
        PovScreenEffectClip clip = this.cases.get(type);
        if (step % 4 == 0) clip.enabled.set(true);
        if (step % 4 == 2)
        {
            this.verifyNative(type, tick >= 200);
            capture.save("effect-integrated-" + type + (tick >= 200 ? "-iris" : "-vanilla"));
        }
        if (step % 4 == 3) clip.enabled.set(false);
    }

    private void verifyNative(String type, boolean iris) throws Exception
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        PovWorldClientCheck.require(frame != null && Math.abs(PovScreenEffects.strength(frame, type) - 0.7F) < 0.0001F,
            "Real film frame did not resolve the enabled native effect");
        MinecraftClient client = MinecraftClient.getInstance();
        if (type.equals("night_vision"))
        {
            LightmapTextureManager lightmap = client.gameRenderer.getLightmapTextureManager();
            Field pixels = LightmapTextureManager.class.getDeclaredField("image");
            pixels.setAccessible(true);
            lightmap.update(0F);
            int on = ((NativeImage) pixels.get(lightmap)).getColor(0, 0) & 255;
            this.cases.get(type).enabled.set(false);
            lightmap.update(0F);
            int off = ((NativeImage) pixels.get(lightmap)).getColor(0, 0) & 255;
            this.cases.get(type).enabled.set(true);
            lightmap.update(0F);
            PovWorldClientCheck.require(on > off, "Native night vision did not brighten the actual world lightmap");
        }
        if (type.equals("darkness"))
        {
            LightmapTextureManager lightmap = client.gameRenderer.getLightmapTextureManager();
            Method factor = LightmapTextureManager.class.getDeclaredMethod("getDarknessFactor", float.class);
            Method pulse = LightmapTextureManager.class.getDeclaredMethod("getDarkness", LivingEntity.class, float.class, float.class);
            factor.setAccessible(true);
            pulse.setAccessible(true);
            PovWorldClientCheck.require(Math.abs((Float) factor.invoke(lightmap, 0F) - 0.7F) < 0.0001F
                && Math.abs((Float) pulse.invoke(lightmap, client.player, 0.7F, 0F) - PovEffectMath.darkness(12F, 0.7F)) < 0.0001F,
                "Native darkness lightmap strength/pulse did not follow frozen film time");
        }
        if (type.equals("blindness") || type.equals("darkness"))
        {
            float start = RenderSystem.getShaderFogStart();
            float end = RenderSystem.getShaderFogEnd();
            FogShape shape = RenderSystem.getShaderFogShape();
            try
            {
                BackgroundRenderer.applyFog(client.gameRenderer.getCamera(), BackgroundRenderer.FogType.FOG_TERRAIN, 128F, false, 0F);
                PovWorldClientCheck.require(Math.abs(RenderSystem.getShaderFogEnd() - PovEffectMath.fogDistance(128F, 0.7F, type.equals("blindness"))) < 0.001F,
                    "Native fog adapter ignored recorded blindness/darkness");
            }
            finally
            {
                RenderSystem.setShaderFogStart(start);
                RenderSystem.setShaderFogEnd(end);
                RenderSystem.setShaderFogShape(shape);
            }
        }
        if (iris && (type.equals("night_vision") || type.equals("blindness") || type.equals("darkness")))
        {
            Class<?> common = Class.forName("net.irisshaders.iris.uniforms.CommonUniforms");
            Method method = common.getDeclaredMethod(type.equals("night_vision") ? "getNightVision" : type.equals("darkness") ? "getDarknessFactor" : "getBlindness");
            method.setAccessible(true);
            PovWorldClientCheck.require(Math.abs((Float) method.invoke(null) - 0.7F) < 0.0001F, "Iris uniforms ignored the recorded native effect");
        }
        PovWorldClientCheck.require(!client.player.hasStatusEffect(StatusEffects.NIGHT_VISION) && !client.player.hasStatusEffect(StatusEffects.BLINDNESS)
            && !client.player.hasStatusEffect(StatusEffects.NAUSEA), "Effect playback modified live statuses");
    }

    private void surfaces(boolean iris) throws Exception
    {
        this.verifyComposition();
        MinecraftClient client = MinecraftClient.getInstance();
        UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
        Link link = Link.bbs("pov_effect_fixture");
        Path output = Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent();
        for (String type : List.of("fire", "frost", "pumpkin", "portal", "spyglass", "suffocation", "underwater", "vignette", "totem"))
        {
            PovScreenEffectClip clip = this.cases.get(type);
            clip.layout.evaluate(12F, 1F);
            HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, link, clip.layout, clip.canvasWidth.get(), clip.canvasHeight.get(),
                context -> PovScreenEffectRenderer.draw(context, clip, 12F));
            Texture texture = BBSModClient.getFramebuffers().framebuffers.get(link).getMainTexture();
            int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try (NativeImage image = new NativeImage(texture.width, texture.height, false))
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
                image.loadFromTextureImage(0, false);
                image.mirrorVertically();
                int visible = 0;
                for (int y = 0; y < image.getHeight(); y += 4)
                {
                    for (int x = 0; x < image.getWidth(); x += 4)
                    {
                        if ((image.getColor(x, y) >>> 24) > 0) visible++;
                    }
                }
                PovWorldClientCheck.require(visible > 20, "Native effect surface is empty: " + type);
                image.writeTo(output.resolve("effect-" + type + (iris ? "-iris" : "-vanilla") + ".png"));
                if (type.equals("fire") || type.equals("portal"))
                {
                    byte[] frozen = image.getBytes();
                    for (int i = 0; i < 7; i++) BBSModClient.getTextures().update();
                    HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, link, clip.layout, clip.canvasWidth.get(), clip.canvasHeight.get(),
                        context -> PovScreenEffectRenderer.draw(context, clip, 12F));
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
                    image.loadFromTextureImage(0, false);
                    image.mirrorVertically();
                    PovWorldClientCheck.require(Arrays.equals(frozen, image.getBytes()), "Frozen effect advanced with texture-manager time: " + type);
                }
            }
            finally
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            }
        }
        System.out.println("PASS: native effect surfaces, frozen animated texture sampling; shaders=" + iris);
    }

    private void verifyComposition() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Field framebuffer = MinecraftClient.class.getDeclaredField("framebuffer");
        framebuffer.setAccessible(true);
        Object previous = framebuffer.get(client);
        SimpleFramebuffer target = new SimpleFramebuffer(16, 9, true, false);
        try (HudRenderScope scope = new HudRenderScope())
        {
            framebuffer.set(client, target);
            target.setClearColor(0F, 0F, 1F, 1F);
            target.clear(false);
            target.beginWrite(true);
            UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
            HudLayout layout = new HudLayout("fixture", 16, 9);
            layout.uniform.width.set(100D);
            layout.uniform.height.set(100D);
            layout.uniform.anchorX.set(0D);
            layout.uniform.anchorY.set(0D);
            layout.uniform.windowX.set(0D);
            layout.uniform.windowY.set(0D);
            layout.uniform.y.set(0D);
            layout.evaluate(0F, 1F);
            HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, Link.bbs("pov_alpha_fixture"), layout,
                context -> context.fill(0, 0, 16, 9, 0x80FF0000));
            try (NativeImage image = ScreenshotRecorder.takeScreenshot(target))
            {
                int pixel = image.getColor(8, 4);
                int red = pixel & 255;
                int blue = (pixel >>> 16) & 255;
                PovWorldClientCheck.require(Math.abs(red - 128) <= 2 && Math.abs(blue - 127) <= 2,
                    "Offscreen alpha was applied twice during composition: red=" + red + ", blue=" + blue);
            }
        }
        finally
        {
            framebuffer.set(client, previous);
            target.delete();
        }
    }
}
