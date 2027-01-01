package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.PackColorPasses;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineStructureNotices;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

import com.mojang.blaze3d.opengl.GlStateManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Lazily instantiates, caches, and renders block entities belonging to a {@link StructureRenderData},
 * handling outline shell collection, color modifier passes, error isolation, and recursion guards.
 */
public class StructureBlockEntities
{
    private static final int MAX_RECURSION_DEPTH = 2;
    private static final ThreadLocal<Integer> RENDER_DEPTH = ThreadLocal.withInitial(() -> 0);

    private List<BlockEntity> entities;
    private final Set<BlockPos> errored = new HashSet<>();
    private World structureWorld;

    public void reset()
    {
        this.entities = null;
        this.structureWorld = null;
        this.errored.clear();
    }

    public void render(
        StructureForm form,
        StructureRenderData data,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        Color tint,
        float formOpacity,
        boolean inert,
        StructureColor effects
    )
    {
        this.render(form, data, matrices, consumers, light, tint, formOpacity, inert, effects, 0F, StructureFilter.NONE);
    }

    public void render(
        StructureForm form,
        StructureRenderData data,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        Color tint,
        float formOpacity,
        boolean inert,
        StructureColor effects,
        float tickDelta,
        StructureFilter filter
    )
    {
        int depth = RENDER_DEPTH.get();

        if (depth >= MAX_RECURSION_DEPTH || data == null)
        {
            return;
        }

        RENDER_DEPTH.set(depth + 1);

        try
        {
            this.renderInternal(form, data, matrices, consumers, light, tint, formOpacity, inert, effects, tickDelta, filter);
        }
        finally
        {
            RENDER_DEPTH.set(depth);
        }
    }

    private void renderInternal(
        StructureForm form,
        StructureRenderData data,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        Color tint,
        float formOpacity,
        boolean inert,
        StructureColor effects,
        float tickDelta,
        StructureFilter filter
    )
    {
        if (!this.ensureInitialized(data))
        {
            return;
        }

        World targetWorld = this.structureWorld != null ? this.structureWorld : MinecraftClient.getInstance().world;
        BlockEntityRenderManager dispatcher = MinecraftClient.getInstance().getBlockEntityRenderDispatcher();
        Vec3i size = data.size;
        ColorBounds structureBox = new ColorBounds(0D, 0D, 0D, size.getX(), size.getY(), size.getZ());

        OutlineMobShells.Scope shells = inert && OutlineBodyMask.drawing()
            ? OutlineMobShells.beginMask(form, matrices, light, structureBox)
            : OutlineMobShells.begin(
                form, inert, tint == null ? 1F : formOpacity, matrices, light,
                inert ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(form),
                structureBox, inert ? null : GlintModifierPlans.tableOf(form)
            );

        int max = BBSSettings.outlineStructureBlockEntities.get();
        int[] drawn = {0};
        boolean tinted = form.tintBlockEntities.get() && tint != null;
        Color base = tint == null ? Color.white() : tint;

        BlockEntityPass pass = (shade, effect, hook) ->
        {
            boolean own = shade != base && (shade.r != base.r || shade.g != base.g || shade.b != base.b || shade.a != base.a);

            if (tinted || own)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(shade));
            }

            if (effect != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL)
                    {
                        GlStateManager._enableBlend();
                    }
                });
            }
            else if (hook != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat(hook);
            }

            try (CustomVertexConsumerProvider.LayerScope scope = effect == null ? null : consumers.withLayerState(BBSShaders.pipelineOf(effect), null, null, true))
            {
                drawn[0] = this.drawBlockEntities(form, matrices, consumers, targetWorld, dispatcher, shells, max, light, tickDelta, filter);
                if (effect != null || hook != null)
                {
                    consumers.draw();
                }
            }
            finally
            {
                if (effect != null || hook != null)
                {
                    CustomVertexConsumerProvider.clearRunnables();
                }

                if (tinted || own)
                {
                    consumers.setSubstitute(null);
                }
            }
        };

        try
        {
            if (effects != null && effects.active() && !inert)
            {
                PackColorPasses.run(
                    effects.plan(), effects.bounds(), effects.root(), base, light,
                    (shade, illumination, hook) -> pass.run(shade, null, hook),
                    (effect, shade, illumination) -> pass.run(shade, effect, null)
                );
            }
            else
            {
                pass.run(base, null, null);
            }

            if (shells.hasLayers())
            {
                OutlineStructureNotices.blockEntitiesOver(form, drawn[0] > max ? max : -1);
            }

            if (shells.hasCuboids())
            {
                consumers.draw();
            }
        }
        finally
        {
            shells.close();
        }
    }

    /**
     * What the manager does, but it skips the ones that are far from the camera by their
     * position, which here is the one inside of the structure and not the one in the world.
     */
    private static void renderBlockEntity(BlockEntityRenderManager dispatcher, BlockEntity blockEntity, World world, float tickDelta, MatrixStack matrices, OrderedRenderCommandQueue queue)
    {
        BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = dispatcher.get(blockEntity);

        if (renderer == null || world == null || !blockEntity.getType().supports(blockEntity.getCachedState()) || MatteWorld.current() == null && BBSRendering.shouldHideChromaBlockEntity(blockEntity))
        {
            return;
        }

        BlockEntityRenderState state = renderer.createRenderState();

        renderer.updateRenderState(blockEntity, state, tickDelta, Vec3d.ofCenter(blockEntity.getPos()), null);
        renderer.render(state, matrices, queue, new CameraRenderState());
    }

    private int drawBlockEntities(
        StructureForm form,
        MatrixStack matrices,
        CustomVertexConsumerProvider consumers,
        World targetWorld,
        BlockEntityRenderManager dispatcher,
        OutlineMobShells.Scope shells,
        int max,
        int light,
        float tickDelta,
        StructureFilter filter
    )
    {
        int[] index = {0};
        OutlineMobShells.Scope[] skipped = {null};

        try
        {
            FormRenderCommands.get().render((queue) ->
            {
                int total = this.entities.size();
                MatrixStack own = SoftFlatDraw.copyOf(matrices);

                /* Before drawing any, because a half of a double chest asks for the light of the other one */
                if (targetWorld != null)
                {
                    for (BlockEntity blockEntity : this.entities)
                    {
                        blockEntity.setWorld(targetWorld);
                    }
                }

                for (int item = 0; item < total; item++)
                {
                    BlockEntity blockEntity = this.entities.get(item);
                    BlockPos pos = blockEntity.getPos();
                    if (filter != null && filter.isActive() && !filter.test(
                        pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F, item, total)) continue;

                    if (this.errored.contains(pos))
                    {
                        continue;
                    }

                    if (index[0] == max && shells.hasLayers())
                    {
                        skipped[0] = OutlineMobShells.begin(form, true, 1F, matrices, light, ColorPassPlan.EMPTY, ColorBounds.UNIT, null);
                    }

                    index[0] += 1;

                    own.push();
                    own.translate(pos.getX(), pos.getY(), pos.getZ());

                    try
                    {
                        renderBlockEntity(dispatcher, blockEntity, targetWorld, form.animateBlockEntities.get() ? tickDelta : 0F, own, queue);
                    }
                    catch (Exception ex)
                    {
                        /* It may have left more in the stack than it took */
                        this.errored.add(pos);
                        own = SoftFlatDraw.copyOf(matrices);

                        continue;
                    }

                    own.pop();
                }
            });
        }
        finally
        {
            if (skipped[0] != null)
            {
                skipped[0].close();
            }
        }

        return index[0];
    }

    private boolean ensureInitialized(StructureRenderData data)
    {
        if (this.entities != null)
        {
            return true;
        }

        World client = MinecraftClient.getInstance().world;

        if (client == null)
        {
            return false;
        }

        this.entities = new ArrayList<>();
        this.errored.clear();

        Map<BlockPos, BlockEntity> byPos = new HashMap<>();

        for (Map.Entry<BlockPos, NbtCompound> entry : data.getBlockEntities().entrySet())
        {
            try
            {
                BlockEntity blockEntity = BlockEntity.createFromNbt(
                    entry.getKey(),
                    data.getBlockState(entry.getKey()),
                    entry.getValue(),
                    client.getRegistryManager()
                );

                if (blockEntity != null)
                {
                    this.entities.add(blockEntity);
                    byPos.put(entry.getKey(), blockEntity);
                }
            }
            catch (Exception ex)
            {
                this.errored.add(entry.getKey());
            }
        }

        this.structureWorld = StructureWorld.create(data, byPos);

        return true;
    }

    @FunctionalInterface
    private interface BlockEntityPass
    {
        void run(Color shade, ShaderProgram effect, Consumer<RenderLayer> hook);
    }
}
