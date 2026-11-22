package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import io.netty.util.collection.IntObjectMap;

public class FilmControllerContext
{
    public final static FilmControllerContext instance = new FilmControllerContext();

    public IntObjectMap<IEntity> entities;
    public IEntity entity;
    public Replay replay;
    public Camera camera;
    public PoseStack stack;
    public MultiBufferSource consumers;
    public StencilMap map;

    public float transition;
    public float animationTick = Float.NaN;
    public int color;
    public float shadowRadius;

    public String bone;
    public boolean local;
    public TransformSpace space = TransformSpace.LOCAL;

    public String bone2;
    public boolean local2;

    public Matrix4f view;

    public String nameTag = "";
    public boolean relative;
    public boolean replayGizmo;
    public boolean hurtOverlay = true;

    public FilmControllerContext()
    {}

    public static Camera cameraFor(LevelRenderContext context)
    {
        return context instanceof SceneContext scene ? scene.camera() : Minecraft.getInstance().gameRenderer.mainCamera();
    }

    private void reset()
    {
        this.animationTick = Float.NaN;
        this.map = null;
        this.shadowRadius = 0F;
        this.color = Colors.WHITE;
        this.bone = null;
        this.local = false;
        this.space = TransformSpace.LOCAL;
        this.bone2 = null;
        this.local2 = false;
        this.view = null;
        this.nameTag = "";
        this.relative = false;
        this.replayGizmo = false;
        this.hurtOverlay = true;
    }

    public FilmControllerContext setup(IntObjectMap<IEntity> entities, IEntity entity, Replay replay, LevelRenderContext context)
    {
        this.reset();

        this.entities = entities;
        this.entity = entity;
        this.replay = replay;
        this.camera = cameraFor(context);
        this.stack = context.poseStack();
        this.consumers = FormUtilsClient.getProvider();
        this.transition = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        return this;
    }

    public FilmControllerContext setup(IntObjectMap<IEntity> entities, IEntity entity, Replay replay, Camera camera, PoseStack stack, MultiBufferSource consumers, float transition)
    {
        this.reset();

        this.entities = entities;
        this.entity = entity;
        this.replay = replay;
        this.camera = camera;
        this.stack = stack;
        this.consumers = consumers;
        this.transition = transition;

        return this;
    }

    public FilmControllerContext animationTick(float tick)
    {
        this.animationTick = tick;

        return this;
    }

    public FilmControllerContext transition(float transition)
    {
        this.transition = transition;

        return this;
    }

    public FilmControllerContext stencil(StencilMap map)
    {
        this.map = map;

        return this;
    }

    public FilmControllerContext shadow(boolean shadow, float shadowRadius)
    {
        this.shadowRadius = shadow ? shadowRadius : 0F;

        return this;
    }

    public FilmControllerContext shadow(float shadowRadius)
    {
        this.shadowRadius = shadowRadius;

        return this;
    }

    public FilmControllerContext color(int overlayColor)
    {
        this.color = overlayColor;

        return this;
    }

    public FilmControllerContext bone(String bone, boolean local)
    {
        this.bone = bone;
        this.local = local;

        return this;
    }

    public FilmControllerContext replayGizmo(boolean enabled)
    {
        this.replayGizmo = enabled;

        return this;
    }

    public FilmControllerContext space(TransformSpace space)
    {
        this.space = space;

        return this;
    }

    public FilmControllerContext view(Matrix4f view)
    {
        this.view = view;

        return this;
    }

    public FilmControllerContext bone2(String bone, boolean local)
    {
        this.bone2 = bone;
        this.local2 = local;

        return this;
    }

    public FilmControllerContext nameTag(String nameTag)
    {
        this.nameTag = nameTag;

        return this;
    }

    public FilmControllerContext relative(boolean relative)
    {
        this.relative = relative;

        return this;
    }

    public FilmControllerContext hurtOverlay(boolean hurtOverlay)
    {
        this.hurtOverlay = hurtOverlay;

        return this;
    }
}
