package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** GameRenderer-owned halo lifecycle; world captures finish after shaderpack composition. */
public final class ModelGlowRenderer implements AutoCloseable
{
    public interface Host
    {
        ModelGlowRenderer bbs$getModelGlow();
    }

    /**
     * The captures that share a target.
     *
     * @param added whether they are only halos, which add up instead of covering each other
     */
    private record Group(float radius, boolean added)
    {}

    private final Map<Group, GlowView> world = new LinkedHashMap<>();
    private final GlowView preview = new GlowView();
    private final GlowCompositePass composite = new GlowCompositePass();
    private boolean worldFrame;

    public static ModelGlowRenderer get()
    {
        return ((Host) MinecraftClient.getInstance().gameRenderer).bbs$getModelGlow();
    }

    public void beginWorld()
    {
        this.worldFrame = true;
        for (GlowView view : this.world.values())
        {
            view.populated = false;
        }
    }

    public void capture(SurfaceColor surface, MatrixStack root, Color color, ModelSurfaceColorPass.Draw draw)
    {
        this.capture(surface, ColorPassPlan.EMPTY, null, root, ColorShaders.ENTITY, color, draw);
    }

    /** With the masks of a glow modifier, placed in {@code bounds} when they are relative to the form. */
    public void capture(SurfaceColor surface, ColorPassPlan layers, ColorBounds bounds, MatrixStack root, ColorShaders shaders, Color color, ModelSurfaceColorPass.Draw draw)
    {
        if (surface.intensity() <= 0F || surface.radius() <= 0F)
        {
            return;
        }
        boolean worldCapture = this.worldFrame && BBSRendering.isRenderingWorld() && !BBSRendering.isRenderingOffscreen();
        GlowView view = worldCapture ? this.worldView(new Group(surface.radius(), layers.isHaloOnly())) : this.preview;
        view.capture(surface, layers, bounds, root, shaders, color, draw);
        if (!worldCapture)
        {
            this.composite.render(view, surface.radius(), false);
            view.populated = false;
        }
    }

    private GlowView worldView(Group group)
    {
        GlowView view = this.world.get(group);
        if (view != null)
        {
            return view;
        }
        /* Animated radii reuse idle targets instead of allocating every frame. */
        Iterator<Map.Entry<Group, GlowView>> iterator = this.world.entrySet().iterator();
        while (iterator.hasNext())
        {
            Map.Entry<Group, GlowView> entry = iterator.next();
            if (!entry.getValue().populated)
            {
                view = entry.getValue();
                iterator.remove();
                break;
            }
        }
        if (view == null)
        {
            view = new GlowView();
        }
        this.world.put(group, view);
        return view;
    }

    public void finishWorld()
    {
        this.worldFrame = false;
        this.world.entrySet().removeIf(entry ->
        {
            GlowView view = entry.getValue();
            if (!view.populated)
            {
                view.close();
                return true;
            }
            this.composite.render(view, entry.getKey().radius(), BBSRendering.isIrisShadersEnabled());
            return false;
        });
    }

    @Override
    public void close()
    {
        for (GlowView view : this.world.values())
        {
            view.close();
        }
        this.world.clear();
        this.preview.close();
        this.composite.close();
    }
}
