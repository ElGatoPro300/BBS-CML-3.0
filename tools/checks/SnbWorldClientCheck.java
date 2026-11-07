import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import net.irisshaders.iris.Iris;

import org.joml.Vector3f;

import org.lwjgl.opengl.GL11;

import java.nio.file.Files;
import java.nio.file.Path;

/** Actual world/entity shader draws in a dedicated fixture world. Does not edit source models. */
public final class SnbWorldClientCheck implements BBSAddonMod
{
    private boolean started;
    private boolean stopped;
    private int ticks;
    private int draws;
    private int plainDraws;
    private String previousPack;
    private boolean previousEnabled;
    private boolean previousPause;
    private boolean previousHud;
    private final ModelForm form = new ModelForm();

    private void restore()
    {
        MinecraftClient.getInstance().options.pauseOnLostFocus = this.previousPause;
        MinecraftClient.getInstance().options.hudHidden = this.previousHud;
        Iris.getIrisConfig().setShaderPackName(this.previousPack);
        Iris.getIrisConfig().setShadersEnabled(this.previousEnabled);
    }

    private void capture(String name) throws Exception
    {
        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            image.writeTo(Path.of("../build/snb-check/world-" + name + ".png"));
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        this.form.model.set("emoticons/Fortnite_Vi_Arctic");
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (this.stopped) return;
            try
            {
                if (!this.started && client.getOverlay() == null)
                {
                    this.started = true;
                    this.previousPause = client.options.pauseOnLostFocus;
                    this.previousHud = client.options.hudHidden;
                    this.previousPack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    this.previousEnabled = Iris.getIrisConfig().areShadersEnabled();
                    Iris.getIrisConfig().setShadersEnabled(false);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    client.createIntegratedServerLoader().createAndStart("snb-world-fixture-" + System.currentTimeMillis(),
                        new LevelInfo("snb-world-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                            true, new GameRules(), DataConfiguration.SAFE_MODE),
                        new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
                }
                if (client.world == null || client.player == null) return;
                this.ticks++;
                if (this.ticks == 30)
                {
                    if (BBSModClient.getModels().loadModel("emoticons/Fortnite_Vi_Arctic") == null) throw new AssertionError("Fortnite did not load");
                    client.options.pauseOnLostFocus = false;
                    client.setScreen(null);
                    client.options.hudHidden = true;
                    client.player.getAbilities().flying = true;
                    client.player.setPosition(client.player.getX(), 180D, client.player.getZ());
                    client.player.setPitch(0F);
                }
                if (this.ticks == 110)
                {
                    if (this.draws < 20) throw new AssertionError("World model did not render");
                    if (FormUtilsClient.getRenderer(this.form) == null) throw new AssertionError("Model renderer unavailable");
                    this.capture("plain");
                    this.plainDraws = this.draws;
                    Iris.getIrisConfig().setShaderPackName("__snb_validation.zip");
                    Iris.getIrisConfig().setShadersEnabled(true);
                    Iris.reload();
                }
                if (this.ticks == 210)
                {
                    if (this.draws - this.plainDraws < 20 || Iris.isFallback()) throw new AssertionError("World Iris model did not render");
                    this.capture("iris");
                    Files.writeString(Path.of("../build/snb-check/WORLD-PASS.txt"), "Actual world draws passed without shaders and with Iris/LabPBR.");
                    System.out.println("PASS: actual Fortnite world/entity draws without shaders and with Iris/LabPBR");
                    this.restore();
                    this.stopped = true;
                    client.scheduleStop();
                }
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: SNB world check");
                error.printStackTrace();
                this.restore();
                this.stopped = true;
                client.scheduleStop();
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
        {
            if (this.ticks < 35 || this.stopped) return;
            MatrixStack stack = context.matrixStack();
            stack.push();
            Vector3f offset = context.camera().getRotation().transform(new Vector3f(0F, -1.15F, -3.2F));
            stack.translate(offset.x, offset.y, offset.z);
            FormRenderingContext rendering = new FormRenderingContext().set(null, new StubEntity(), stack, 0xF000F0, OverlayTexture.DEFAULT_UV, 0F).camera(context.camera());
            FormUtilsClient.render(this.form, rendering);
            stack.pop();
            this.draws++;
            if (GL11.glGetError() != GL11.GL_NO_ERROR) throw new AssertionError("World draw OpenGL error");
        });
    }
}
