import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.utils.colors.Color;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import net.irisshaders.iris.Iris;

import org.joml.Vector3f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLDebugMessageCallback;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** World entity programs and queued structure draws, including animated Value restoration. */
public final class FormColorWorldClientCheck implements BBSAddonMod
{
    private final List<Form> forms = new ArrayList<>();
    private boolean started;
    private boolean stopped;
    private boolean pause;
    private boolean hud;
    private boolean shaders;
    private String pack;
    private int ticks;
    private int draws;
    private int plainDraws;
    private int glErrors;

    private void setupForms()
    {
        String id = StructureManager.nextPreviewId();
        StructureManager.setPreview(StructureRenderData.create(id, new Vec3i(2, 2, 1), Map.of(
            new BlockPos(0, 0, 0), Blocks.WHITE_WOOL.getDefaultState(),
            new BlockPos(1, 0, 0), Blocks.RED_WOOL.getDefaultState(),
            new BlockPos(0, 1, 0), Blocks.GLASS.getDefaultState(),
            new BlockPos(1, 1, 0), Blocks.OAK_LEAVES.getDefaultState()), Map.of()));
        SpatialColorMask mask = new SpatialColorMask(true, SpatialColorMask.Shape.BOX,
            new SpatialColorMask.Vector(-0.5F, 1F, 0F), SpatialColorMask.Vector.ZERO,
            new SpatialColorMask.Vector(1F, 3F, 3F), 0.1F);

        for (int i = 0; i < 3; i++)
        {
            StructureForm form = new StructureForm();
            form.structure.set(id);

            if (i > 0)
            {
                form.colorEffects.set(new ColorEffects(0F, 1F, 120F, 1F, mask,
                    new SurfaceColor(0F, 1F, 0F, 1F, mask), SurfaceColor.DISABLED));
            }
            if (i == 2)
            {
                form.color.set(new Color(1F, 1F, 1F, 0.5F));
            }
            this.forms.add(form);
        }

        BlockForm block = new BlockForm();
        block.blockState.set(Blocks.WHITE_WOOL.getDefaultState());
        block.colorEffects.set(new ColorEffects(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED,
            new SurfaceColor(0F, 0F, 1F, 1F, SpatialColorMask.DISABLED), SurfaceColor.DISABLED));
        this.forms.add(block);
        ItemForm item = new ItemForm();
        item.stack.set(new ItemStack(Items.WHITE_WOOL));
        item.colorEffects.set(block.colorEffects.get());
        this.forms.add(item);
    }

    private void capture(String name) throws Exception
    {
        Files.createDirectories(Path.of("../build/form-color-check"));

        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            image.writeTo(Path.of("../build/form-color-check/world-" + name + ".png"));
        }
    }

    private void stop(MinecraftClient client)
    {
        client.options.pauseOnLostFocus = this.pause;
        client.options.hudHidden = this.hud;
        Iris.getIrisConfig().setShaderPackName(this.pack);
        Iris.getIrisConfig().setShadersEnabled(this.shaders);
        StructureManager.setPreview(null);
        this.stopped = true;
        client.scheduleStop();
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (this.stopped) return;
            try
            {
                if (!this.started && client.getOverlay() == null)
                {
                    this.started = true;
                    this.pause = client.options.pauseOnLostFocus;
                    this.hud = client.options.hudHidden;
                    this.pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    this.shaders = Iris.getIrisConfig().areShadersEnabled();
                    GL43.glDebugMessageCallback((src, type, id, severity, length, message, user) ->
                    {
                        if (type == GL43.GL_DEBUG_TYPE_ERROR && this.ticks >= 20)
                        {
                            this.glErrors++;
                            if (this.glErrors == 1)
                            {
                                System.err.println(GLDebugMessageCallback.getMessage(length, message));
                                new Exception("World GL error").printStackTrace();
                            }
                        }
                    }, 0L);
                    GL11.glEnable(GL43.GL_DEBUG_OUTPUT_SYNCHRONOUS);
                    this.setupForms();
                    Iris.getIrisConfig().setShadersEnabled(false);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    client.options.pauseOnLostFocus = false;
                    client.createIntegratedServerLoader().createAndStart("form-color-fixture-" + System.currentTimeMillis(),
                        new LevelInfo("form-color-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(), DataConfiguration.SAFE_MODE), new GeneratorOptions(1L, false, false),
                        WorldPresets::createDemoOptions, client.currentScreen);
                }
                if (client.world == null || client.player == null) return;
                this.ticks++;
                if (this.ticks == 20)
                {
                    client.setScreen(null);
                    client.options.hudHidden = true;
                    client.player.getAbilities().flying = true;
                    client.player.setPosition(client.player.getX(), 180D, client.player.getZ());
                    client.player.setPitch(0F);
                }
                if (this.ticks == 90)
                {
                    if (this.draws < 20) throw new AssertionError("World forms did not render");
                    this.capture("plain");
                    this.plainDraws = this.draws;
                    Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3_IRLights");
                    Iris.getIrisConfig().setShadersEnabled(true);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    client.worldRenderer.reload();
                }
                if (this.ticks == 190)
                {
                    if (this.draws - this.plainDraws < 20 || Iris.isFallback() || !BBSRendering.isIrisShadersEnabled()) throw new AssertionError("Iris world draw unavailable");
                    this.capture("iris");
                    if (this.glErrors != 0) throw new AssertionError("World OpenGL debug errors: " + this.glErrors);
                    Files.writeString(Path.of("../build/form-color-check/WORLD-PASS.txt"), "Structure/block/item world draws passed, including soft queues, with Iris ON and OFF.");
                    System.out.println("PASS form color actual world and soft queue draws, Iris ON/OFF");
                    this.stop(client);
                }
            }
            catch (Throwable failure)
            {
                System.err.println("FAIL form color world check");
                failure.printStackTrace();
                this.stop(client);
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(context ->
        {
            if (this.stopped || this.ticks < 20) return;
            MatrixStack stack = context.matrixStack();

            for (int i = 0; i < this.forms.size(); i++)
            {
                stack.push();
                Vector3f offset = context.camera().getRotation().transform(new Vector3f((i - 2) * 2.4F, -1F, -9F));
                stack.translate(offset.x, offset.y, offset.z);
                FormRenderingContext rendering = new FormRenderingContext().set(null, new StubEntity(), stack,
                    0xF000F0, OverlayTexture.DEFAULT_UV, 0F).camera(context.camera());
                FormUtilsClient.render(this.forms.get(i), rendering);
                stack.pop();
            }

            this.draws++;
            if (GL11.glGetError() != GL11.GL_NO_ERROR) throw new AssertionError("World form OpenGL error");
        });
    }
}
