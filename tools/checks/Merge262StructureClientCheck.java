import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.forms.structure.StructureBaker;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.StructureFormRenderer;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureFilter;
import mchorse.bbs_mod.forms.structure.StructureGpuBuffer;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps one live structure renderer across shader toggles and pack reloads. */
public final class Merge262StructureClientCheck implements BBSAddonMod
{
    private boolean started;
    private int frames;
    private int phase;

    private StructureRenderWorld bakeWorld;
    private StructureRenderData data;
    private BakedStructure cached;
    private StructureFormRenderer renderer;
    private StructureGpuBuffer gpu;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static Object field(Object owner, String name) throws Exception
    {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static String colors(BakedStructure structure) throws Exception
    {
        Field field = BakedStructure.class.getDeclaredField("layers");
        field.setAccessible(true);
        long total = 0L;
        int count = 0;
        int minimum = 255;
        int maximum = 0;
        for (Object layer : (List<?>) field.get(structure))
        {
            Method data = layer.getClass().getDeclaredMethod("data");
            Method vertices = layer.getClass().getDeclaredMethod("vertexCount");
            data.setAccessible(true);
            vertices.setAccessible(true);
            ByteBuffer bytes = (ByteBuffer) data.invoke(layer);
            int size = (Integer) vertices.invoke(layer);
            for (int i = 0; i < size; i++)
            {
                int value = Byte.toUnsignedInt(bytes.get(i * 32 + 12));
                total += value;
                minimum = Math.min(minimum, value);
                maximum = Math.max(maximum, value);
                count++;
            }
        }
        return "[count=" + count + ",sum=" + total + ",min=" + minimum + ",max=" + maximum + "]";
    }

    private void check() throws Exception
    {
        if (this.phase == 0)
        {
            Field cacheField = TransformPatcher.class.getDeclaredField("cache");
            cacheField.setAccessible(true);
            Map<?, ?> cache = (Map<?, ?>) cacheField.get(null);
            int index = 0;
            for (Object item : cache.values())
            {
                Map<?, ?> sources = (Map<?, ?>) item;
                Object fragment = sources.get(PatchShaderType.FRAGMENT);
                if (fragment == null || !fragment.toString().contains("GlintAlpha")) continue;
                for (Map.Entry<?, ?> entry : sources.entrySet())
                {
                    Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("cached-glint-" + index + "-" + entry.getKey() + ".glsl"), entry.getValue().toString());
                }
                index++;
            }
            System.out.println("DEBUG glint cache sources=" + index);
        }

        if (this.data == null)
        {
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
            blocks.put(new BlockPos(0, 0, 0), Blocks.STONE.defaultBlockState());
            blocks.put(new BlockPos(1, 0, 0), Blocks.OAK_LEAVES.defaultBlockState());
            blocks.put(new BlockPos(0, 1, 0), Blocks.OAK_LEAVES.defaultBlockState());
            this.data = StructureRenderData.create(StructureManager.nextPreviewId(),
                new Vec3i(2, 2, 1), blocks, Map.of());
            StructureManager.setPreview(this.data);
            StructureForm form = new StructureForm();
            form.structure.set(this.data.id);
            this.renderer = new StructureFormRenderer(form);
            Method ensureData = this.renderer.getClass().getDeclaredMethod("ensureData");
            ensureData.setAccessible(true);
            ensureData.invoke(this.renderer);
            this.gpu = (StructureGpuBuffer) field(this.renderer, "gpuBuffer");
        }
        if (this.cached != null)
        {
            require(!this.cached.isValidFor(this.bakeWorld), "Old shader lighting stayed valid after a pipeline change");
        }
        Method ensureBaked = this.renderer.getClass().getDeclaredMethod("ensureBaked", StructureFilter.class);
        ensureBaked.setAccessible(true);
        ensureBaked.invoke(this.renderer, StructureFilter.NONE);
        BakedStructure rebuilt = (BakedStructure) field(this.renderer, "baked");
        this.bakeWorld = (StructureRenderWorld) field(this.renderer, "bakeWorld");
        require(rebuilt != this.cached && rebuilt.isValidFor(this.bakeWorld), "Live structure did not rebuild its lighting");
        require(field(this.gpu, "cachedBaked") == null && ((List<?>) field(this.gpu, "layers")).isEmpty(),
            "GPU buffers from the previous shading mode survived the rebuild");
        BakedStructure fresh = StructureBaker.bake(this.data, this.bakeWorld, false);
        require(colors(rebuilt).equals(colors(fresh)), "Rebuilt lighting differs from a fresh bake in the current mode");
        if (this.phase == 2)
        {
            require(!colors(this.cached).equals(colors(rebuilt)), "Fixture did not reproduce the shader/vanilla shading difference");
        }
        Method upload = this.gpu.getClass().getDeclaredMethod("ensureUploaded", BakedStructure.class, int.class);
        upload.setAccessible(true);
        require((Boolean) upload.invoke(this.gpu, rebuilt, LightTexture.FULL_BRIGHT),
            "Rebuilt structure could not upload its GPU buffers");
        require(field(this.gpu, "cachedBaked") == rebuilt, "GPU cache retained the old mesh");
        ensureBaked.invoke(this.renderer, StructureFilter.NONE);
        require(field(this.renderer, "baked") == rebuilt && field(this.gpu, "cachedBaked") == rebuilt,
            "Unchanged structures rebuild every frame");
        this.cached = rebuilt;
        System.out.println("PASS: structure shading, GPU cache replacement and stable reuse; phase=" + this.phase
            + " shaders=" + BBSRendering.isIrisShadersEnabled() + " colors=" + colors(rebuilt));
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("structure-lighting-run"), "Use a disposable structure-lighting-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("structure-lighting-" + System.currentTimeMillis(),
                    new LevelSettings("Merge fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            else if (this.phase == 1 || this.phase == 3)
            {
                BBSRendering.toggleIrisShaders();
                this.phase++;
                this.frames = 0;
            }
            else if (this.phase == 5)
            {
                IrisUtils.reloadShaders();
                this.phase = 6;
                this.frames = 0;
            }
            else if (this.phase == 7)
            {
                if (this.gpu != null)
                {
                    this.gpu.delete();
                }
                StructureManager.setPreview(null);
                client.stop();
            }
        });
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3 || this.phase == 5 || this.phase == 7)
            {
                return;
            }
            try (RenderPassState state = new RenderPassState(true))
            {
                this.check();
                this.phase++;
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                this.phase = 7;
            }
        });
    }
}
