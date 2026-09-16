package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;

import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;

@Environment(EnvType.CLIENT)
@Mixin(value = ShadowRenderer.class, remap = false)
public class ShadowRendererMixin
{
    @Inject(method = "renderEntities", at = @At("TAIL"))
    private void bbs$renderFormsShadows(LevelRendererAccessor levelRenderer,
                                        EntityRenderDispatcher dispatcher,
                                        VertexConsumerProvider.Immediate consumers,
                                        MatrixStack shadowStack,
                                        float tickDelta,
                                        Frustum frustum,
                                        double camX,
                                        double camY,
                                        double camZ,
                                        CallbackInfoReturnable<Integer> cir)
    {
        if (!ShadowRenderer.ACTIVE)
        {
            return;
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();
        Camera gameCamera = MinecraftClient.getInstance().gameRenderer.getCamera();
        RenderSystem.enableDepthTest();

        /* Caso 1: Panel de Film abierto (editor) */
        if (menu instanceof UIDashboard dashboard)
        {
            UIDashboardPanel panel = dashboard.getPanels().panel;

            if (panel instanceof UIFilmPanel filmPanel)
            {
                UIFilmController controller = filmPanel.getController();

                if (controller != null && controller.editorController != null)
                {
                    FilmEditorController editorController = controller.editorController;

                    if (editorController.film != null)
                    {
                        boolean isPlaying = controller.isPlaying();
                        float transition = isPlaying ? tickDelta : 0.0F;
                        List<Replay> replays = editorController.film.replays.getList();

                        Iterator<Entry<Integer, IEntity>> it = editorController.getEntities().entrySet().iterator();
                        while (it.hasNext())
                        {
                            Entry<Integer, IEntity> entry = it.next();
                            int index = entry.getKey();
                            IEntity entity = entry.getValue();

                            if (index < 0 || index >= replays.size())
                            {
                                continue;
                            }

                            Replay replay = replays.get(index);
                            if ((Boolean) replay.actor.get())
                            {
                                continue;
                            }

                            if (entity.getForm() == null)
                            {
                                continue;
                            }

                            FilmControllerContext context = FilmControllerContext.instance
                                .setup(editorController.getEntities(), entity, replay, gameCamera, shadowStack, consumers, transition)
                                .film(editorController.film)
                                .relative(replay.relative.get())
                                .isShadowPass(true)
                                .viewMatrix(new Matrix4f(shadowStack.peek().getPositionMatrix()));

                            BaseFilmController.renderEntity(context);
                        }
                    }
                }
            }
        }
        /* Caso 2: Sin panel de film - renderizar controladores activos y grabador */
        else
        {
            Films films = BBSModClient.getFilms();

            for (BaseFilmController controller : films.getControllers())
            {
                float transition = controller.paused ? 0.0F : tickDelta;
                List<Replay> replays = controller.film.replays.getList();

                Iterator<Entry<Integer, IEntity>> it = controller.getEntities().entrySet().iterator();
                while (it.hasNext())
                {
                    Entry<Integer, IEntity> entry = it.next();
                    int index = entry.getKey();
                    IEntity entity = entry.getValue();

                    if (index < 0 || index >= replays.size())
                    {
                        continue;
                    }

                    Replay replay = replays.get(index);
                    if ((Boolean) replay.actor.get())
                    {
                        continue;
                    }

                    if (entity.getForm() == null)
                    {
                        continue;
                    }

                    FilmControllerContext context = FilmControllerContext.instance
                        .setup(controller.getEntities(), entity, replay, gameCamera, shadowStack, consumers, transition)
                        .film(controller.film)
                        .relative(replay.relative.get())
                        .isShadowPass(true)
                        .viewMatrix(new Matrix4f(shadowStack.peek().getPositionMatrix()));

                    BaseFilmController.renderEntity(context);
                }
            }

            Recorder recorder = films.getRecorder();
            if (recorder != null)
            {
                float transition = recorder.paused ? 0.0F : tickDelta;
                List<Replay> replays = recorder.film.replays.getList();

                Iterator<Entry<Integer, IEntity>> it = recorder.getEntities().entrySet().iterator();
                while (it.hasNext())
                {
                    Entry<Integer, IEntity> entry = it.next();
                    int index = entry.getKey();
                    IEntity entity = entry.getValue();

                    if (index < 0 || index >= replays.size())
                    {
                        continue;
                    }

                    Replay replay = replays.get(index);
                    if ((Boolean) replay.actor.get())
                    {
                        continue;
                    }

                    if (entity.getForm() == null)
                    {
                        continue;
                    }

                    FilmControllerContext context = FilmControllerContext.instance
                        .setup(recorder.getEntities(), entity, replay, gameCamera, shadowStack, consumers, transition)
                        .film(recorder.film)
                        .relative(replay.relative.get())
                        .isShadowPass(true)
                        .viewMatrix(new Matrix4f(shadowStack.peek().getPositionMatrix()));

                    BaseFilmController.renderEntity(context);
                }
            }
        }

        /* Bloques de modelos */
        for (ModelBlockEntity modelBlock : new ArrayList<>(BBSRendering.capturedModelBlocks))
        {
            ModelBlockEntityRenderer.renderIntoShadowMap(modelBlock, shadowStack, consumers, tickDelta, camX, camY, camZ);
        }

        consumers.draw();
    }
}
