package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.FormRenderEvents;
import mchorse.bbs_mod.client.rendering.armor.SoftArmorLayers;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.sync.OversizedRowPainter;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.renderers.AnchorFormRenderer;
import mchorse.bbs_mod.forms.renderers.BillboardFormRenderer;
import mchorse.bbs_mod.forms.renderers.BlockFormRenderer;
import mchorse.bbs_mod.forms.renderers.ExtrudedFormRenderer;
import mchorse.bbs_mod.forms.renderers.FluidFormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.forms.renderers.ItemFormRenderer;
import mchorse.bbs_mod.forms.renderers.LabelFormRenderer;
import mchorse.bbs_mod.forms.renderers.LightFormRenderer;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.ParticleFormRenderer;
import mchorse.bbs_mod.forms.renderers.ParticleGroupFormRenderer;
import mchorse.bbs_mod.forms.renderers.ParticleStreamFormRenderer;
import mchorse.bbs_mod.forms.renderers.PathFormRenderer;
import mchorse.bbs_mod.forms.renderers.StructureFormRenderer;
import mchorse.bbs_mod.forms.renderers.TrailFormRenderer;
import mchorse.bbs_mod.forms.renderers.VanillaParticleFormRenderer;
import mchorse.bbs_mod.forms.renderers.VideoFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.chunk.BlockBufferBuilderStorage;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.Stack;
import java.util.concurrent.ConcurrentHashMap;

public class FormUtilsClient
{
    private static final Logger LOGGER = LoggerFactory.getLogger(FormUtilsClient.class);

    /* Form classes already reported as having no renderer, so the log gets one line per class, not one per frame */
    private static final Set<Class<?>> MISSING_RENDERER_REPORTED = ConcurrentHashMap.newKeySet();
    /** The places where the draw of a form failed. */
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private static Map<Class, IFormRendererFactory> map = new HashMap<>();
    private static CustomVertexConsumerProvider customVertexConsumerProvider;
    private static Stack<Form> currentForm = new Stack<>();

    static
    {
        BlockBufferBuilderStorage storage = new BlockBufferBuilderStorage();
        SortedMap sortedMap = Util.make(new Object2ObjectLinkedOpenHashMap(), map -> {
            map.put(TexturedRenderLayers.getEntitySolid(), storage.get(RenderLayer.getSolid()));
            map.put(TexturedRenderLayers.getEntityCutout(), storage.get(RenderLayer.getCutout()));
            map.put(TexturedRenderLayers.getBannerPatterns(), storage.get(RenderLayer.getCutoutMipped()));
            map.put(TexturedRenderLayers.getEntityTranslucentCull(), storage.get(RenderLayer.getTranslucent()));
            assignBufferBuilder(map, TexturedRenderLayers.getShieldPatterns());
            assignBufferBuilder(map, TexturedRenderLayers.getBeds());
            assignBufferBuilder(map, TexturedRenderLayers.getShulkerBoxes());
            assignBufferBuilder(map, TexturedRenderLayers.getSign());
            assignBufferBuilder(map, TexturedRenderLayers.getHangingSign());
            map.put(TexturedRenderLayers.getChest(), new BufferBuilder(786432));
            assignBufferBuilder(map, RenderLayer.getArmorGlint());
            assignBufferBuilder(map, RenderLayer.getArmorEntityGlint());
            assignBufferBuilder(map, SoftArmorLayers.irisGlint());
            assignBufferBuilder(map, RenderLayer.getGlint());
            assignBufferBuilder(map, RenderLayer.getDirectGlint());
            assignBufferBuilder(map, RenderLayer.getGlintTranslucent());
            assignBufferBuilder(map, RenderLayer.getEntityGlint());
            assignBufferBuilder(map, RenderLayer.getDirectEntityGlint());
            assignBufferBuilder(map, RenderLayer.getWaterMask());
            ModelLoader.BLOCK_DESTRUCTION_RENDER_LAYERS.forEach(renderLayer -> assignBufferBuilder(map, renderLayer));
        });

        customVertexConsumerProvider = new CustomVertexConsumerProvider(new BufferBuilder(1536), sortedMap);

        register(BillboardForm.class, BillboardFormRenderer<BillboardForm>::new);
        register(VideoForm.class, VideoFormRenderer::new);
        register(ExtrudedForm.class, ExtrudedFormRenderer::new);
        register(LabelForm.class, LabelFormRenderer::new);
        register(ModelForm.class, ModelFormRenderer::new);
        register(ShapeForm.class, ModelFormRenderer::new);
        register(ParticleForm.class, ParticleFormRenderer::new);
        register(BlockForm.class, BlockFormRenderer::new);
        register(StructureForm.class, StructureFormRenderer::new);
        register(ItemForm.class, ItemFormRenderer::new);
        register(AnchorForm.class, AnchorFormRenderer::new);
        register(PathForm.class, PathFormRenderer::new);
        register(MobForm.class, MobFormRenderer::new);
        register(VanillaParticleForm.class, VanillaParticleFormRenderer::new);
        register(ParticleGroupForm.class, ParticleGroupFormRenderer::new);
        register(ParticleStreamForm.class, ParticleStreamFormRenderer::new);
        register(TrailForm.class, TrailFormRenderer::new);
        register(FramebufferForm.class, FramebufferFormRenderer::new);
        register(FluidForm.class, FluidFormRenderer::new);
        register(LightForm.class, LightFormRenderer::new);
    }

    private static void assignBufferBuilder(Object2ObjectLinkedOpenHashMap<RenderLayer, BufferBuilder> builderStorage, RenderLayer layer)
    {
        builderStorage.put(layer, new BufferBuilder(layer.getExpectedBufferSize()));
    }

    public static CustomVertexConsumerProvider getProvider()
    {
        return customVertexConsumerProvider;
    }

    public static <T extends Form> void register(Class<? extends T> clazz, IFormRendererFactory<T> function)
    {
        map.put(clazz, function);
    }

    public static Form getCurrentForm()
    {
        return currentForm.isEmpty() ? null : currentForm.peek();
    }

    public static FormRenderer getRenderer(Form form)
    {
        if (form == null)
        {
            return null;
        }

        if (form.getRenderer() instanceof FormRenderer renderer)
        {
            return renderer;
        }

        IFormRendererFactory factory = null;

        for (Class<?> clazz = form.getClass(); clazz != null && clazz != Object.class; clazz = clazz.getSuperclass())
        {
            factory = map.get(clazz);

            if (factory != null)
            {
                break;
            }
        }

        if (factory != null)
        {
            FormRenderer formRenderer = factory.create(form);

            form.setRenderer(formRenderer);

            return formRenderer;
        }

        reportMissingRenderer(form);

        return null;
    }

    /**
     * Collects the matrices of a form, or an empty cache when the form has no renderer.
     * A form without a renderer usually belongs to an addon that failed to load or to register it.
     */
    public static MatrixCache collectMatrices(Form form, IEntity entity, float transition)
    {
        return collectMatrices(form, entity, transition, false);
    }

    /** @param framebufferContentRaw see {@link MatrixCache#framebufferContentRaw} */
    public static MatrixCache collectMatrices(Form form, IEntity entity, float transition, boolean framebufferContentRaw)
    {
        FormRenderer renderer = getRenderer(form);

        return renderer == null ? new MatrixCache().framebufferContentRaw(framebufferContentRaw) : renderer.collectMatrices(entity, transition, framebufferContentRaw);
    }

    /** The ones of the pose alone, see {@link MatrixCache#unsolved}. */
    public static MatrixCache collectPosedMatrices(Form form, IEntity entity, float transition)
    {
        MatrixCache matrices = new MatrixCache().unsolved(true);

        collectMatrices(form, entity, new MatrixStack(), matrices, "", transition);

        return matrices;
    }

    /** Collects the matrices of a body part form into the shared cache; a form without a renderer adds none */
    public static void collectMatrices(Form form, IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            renderer.collectMatrices(entity, stack, matrices, prefix, transition);
        }
    }

    /** Applies the group pose of the modifiers below a Trail; a form without a renderer has none */
    public static void applyGroupPose(Form form, MatrixStack stack)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            renderer.applyGroupPose(stack);
        }
    }

    private static void reportMissingRenderer(Form form)
    {
        if (MISSING_RENDERER_REPORTED.add(form.getClass()))
        {
            LOGGER.warn("No form renderer is registered for {} (form id '{}'). It will not be drawn and its editors may be unavailable. The addon that provides it probably failed to load or to register its renderer; check the log for \"Failed to initialize BBS addon\".", form.getClass().getName(), form.getFormId());
        }
    }

    public static void renderUI(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            if (form instanceof ModelForm model)
            {
                int mode = BBSSettings.modelPreviewMode.get();

                if (mode != BBSSettings.MODEL_PREVIEW_OPTIMIZED)
                {
                    renderer.renderUI(context, x1, y1, x2, y2);
                }
                else
                {
                    BBSModClient.getTextures().getModelPreviews().render(model, context, x1, y1, x2, y2);
                }
            }
            else renderer.renderUI(context, x1, y1, x2, y2);
        }

        OversizedRowPainter.paintFormCell(form, context, x1, y1, x2, y2);
        AssetLockUi.renderFormCellOverlay(form, context, x1, y1, x2, y2);
    }

    /**
     * Renders a saved user-category form card using the GPU + persistent PNG preview cache when
     * idle, and switches to live 3D rendering while hovered so poses/rotations stay interactive.
     */
    public static void renderUICached(Form form, UIContext context, int x1, int y1, int x2, int y2, boolean hovered)
    {
        if (!hovered && (BBSSettings.formPreviewCache == null || BBSSettings.formPreviewCache.get()))
        {
            BBSModClient.getTextures().getModelPreviews().render(form, context, x1, y1, x2, y2);
            OversizedRowPainter.paintFormCell(form, context, x1, y1, x2, y2);
            AssetLockUi.renderFormCellOverlay(form, context, x1, y1, x2, y2);

            return;
        }

        renderUI(form, context, x1, y1, x2, y2);
    }

    /** The preview of a form with no cards of its name or its hotkey on top. */
    public static void renderUIPlain(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            renderer.renderUIPlain(context, x1, y1, x2, y2);
        }
    }

    /** How many forms are being drawn one inside the other right now: 1 for a form on its own, more for its body parts, held models and so on. */
    public static int renderDepth()
    {
        return currentForm.size();
    }

    public static void render(Form form, FormRenderingContext context)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            currentForm.push(form);

            notifyGuarded(FormRenderEvents.BEFORE.invoker(), FormRenderEvents.hasBeforeListeners(), form, context);

            Runnable keep = context.keep();

            try
            {
                renderer.render(context);
            }
            catch (Exception e)
            {
                keep.run();
                report(form, e);
                form.unapplyStates();
            }

            /* After the catch, so a listener that pushed something in BEFORE still gets to
             * pop it when the form's own renderer threw. */
            notifyGuarded(FormRenderEvents.AFTER.invoker(), FormRenderEvents.hasAfterListeners(), form, context);

            currentForm.pop();
        }
    }

    /** A form that fails does it in every frame: each place is written down once. */
    private static void report(Form form, Exception exception)
    {
        StackTraceElement[] trace = exception.getStackTrace();

        if (FAILED.add(form.getClass().getName() + exception.getClass().getName() + (trace.length == 0 ? "" : trace[0])))
        {
            LOGGER.error("A form could not be drawn ({})", form.getClass().getSimpleName(), exception);
        }
    }

    /**
     * Runs the listeners of {@link FormRenderEvents#BEFORE} or {@link FormRenderEvents#AFTER} and puts back the depth
     * state and the culling they changed: a listener that flushes a vertex consumer leaves the depth test off, and a
     * form drawn without a render layer (billboard, video, framebuffer) would then show through the world.
     */
    private static void notifyGuarded(FormRenderEvents.Render listeners, boolean listened, Form form, FormRenderingContext context)
    {
        if (!listened)
        {
            return;
        }

        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            listeners.onFormRender(form, context);
        }
        finally
        {
            if (cull)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }
    }

    public static List<String> getBones(Form form)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            return renderer.getBones();
        }

        return Collections.emptyList();
    }

    public static interface IFormRendererFactory <T extends Form>
    {
        public FormRenderer<T> create(T form);
    }
}
