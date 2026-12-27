package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The holes of the quads that are written into one buffer. They can be of several limbs, and as many blocks are not gone in all of them: each one is a group, and each vertex says which one it is of.
 * Render thread only.
 */
public final class HoleBatch
{
    /** How long it is not looked again whether the program of a layer takes the holes: another pack or program can come. */
    private static final long TRY_AGAIN = 5_000_000_000L;

    /** What waits to be drawn, by its layer. */
    private static final Map<RenderLayer, HoleBatch> WAITING = new IdentityHashMap<>();
    /** What was found of each layer, for each kind of pass ({@link #pass}). */
    private static final Map<RenderLayer, Support[]> SUPPORTS = new WeakHashMap<>();
    private static final int PASSES = 4;
    private static Holes drawing;

    /** What the quads of a layer do about the holes. */
    public enum Lane
    {
        /** They are cut, as nothing leaves the pixels out for them. */
        CUT,
        /** They say where they are on the page. */
        HOLED,
        /** The same, in the place of their light: a text has no overlay. */
        LIT,
        /** They are only seen right over what was drawn before (a glint), so what matters is that they have the same shape. */
        OVER
    }

    /** @param until when it has to be looked at again */
    private record Support(Lane lane, long until)
    {}

    private record Group(GeometryQuads.Apart quads, int overlay)
    {}

    /** The one of its first group: a draw has only one texture. */
    private HolePage page;
    private final List<Group> groups = new ArrayList<>();
    /** The ones of something that has a picture of its own, in the place of the groups, or {@code null}. */
    private Holes own;

    /** A pack draws a layer with programs of its own, and with others to its shadows. */
    private static int pass()
    {
        return (BBSRendering.isIrisShadersEnabled() ? 1 : 0) + (BBSRendering.isIrisShadowPass() ? 2 : 0);
    }

    private static void keep(RenderLayer layer, Lane lane, long until)
    {
        SUPPORTS.computeIfAbsent(layer, (key) -> new Support[PASSES])[pass()] = new Support(lane, until);
    }

    private static Lane look(RenderLayer layer)
    {
        String slot = HoleSources.slotOf(layer.getVertexFormat());

        if (slot == null)
        {
            /* A glint tests that its depth is the same: the holes left none. When what is under it had to be cut, so has it */
            boolean over = layer.getVertexFormat().equals(VertexFormats.POSITION_TEXTURE) && layer.toString().contains("depth_test[==]");

            return over && Holes.areSupportedByBlocks() ? Lane.OVER : Lane.CUT;
        }

        layer.startDrawing();

        try
        {
            return !HoleScope.supports(RenderSystem.getShader()) ? Lane.CUT : slot.equals(HoleSources.LIGHT) ? Lane.LIT : Lane.HOLED;
        }
        finally
        {
            layer.endDrawing();
        }
    }

    public static Lane laneOf(RenderLayer layer)
    {
        Support[] known = SUPPORTS.get(layer);
        Support support = known == null ? null : known[pass()];

        if (support != null && support.until() > System.nanoTime())
        {
            return support.lane();
        }

        Lane lane = look(layer);

        keep(layer, lane, System.nanoTime() + TRY_AGAIN);

        return lane;
    }

    /** @return the one of the buffer of a layer until it is drawn */
    public static HoleBatch of(RenderLayer layer)
    {
        return WAITING.computeIfAbsent(layer, (key) -> new HoleBatch());
    }

    /** Gives the next draw of a layer the holes of something that has a picture of its own. */
    public static void hold(RenderLayer layer, Holes holes)
    {
        of(layer).own = holes;
    }

    /** Right before a buffer is drawn, with the program of its layer already set. */
    public static void begin(RenderLayer layer)
    {
        HoleBatch batch = WAITING.isEmpty() ? null : WAITING.remove(layer);
        ShaderProgram program = RenderSystem.getShader();

        end();

        if (batch == null || batch.own == null && batch.groups.isEmpty())
        {
            return;
        }

        if (HoleScope.supports(program) && HoleScope.slotOf(program) != Attributes.OVERLAY_UV)
        {
            /* The vertices the game writes do not have the attribute this one takes the places from */
            return;
        }

        if (!HoleScope.supports(program))
        {
            /* It was another one when it was looked at */
            keep(layer, Lane.CUT, System.nanoTime() + TRY_AGAIN);

            return;
        }

        drawing = batch.own == null ? batch.holes() : batch.own;
        drawing.begin(program, OverlayTexture.DEFAULT_UV);
    }

    /** @return the holes of what is about to be drawn with a layer, for who draws it with another program before, or {@code null}. They stay for the layer */
    public static Holes holesOf(RenderLayer layer)
    {
        HoleBatch batch = WAITING.get(layer);

        return batch == null || batch.own == null && batch.groups.isEmpty() ? null : batch.own == null ? batch.holes() : batch.own.again();
    }

    /** Once it is drawn. */
    public static void end()
    {
        if (drawing != null)
        {
            drawing.finish();
            drawing = null;
        }
    }

    /** Draws what was written with it, for one that is not of a layer. */
    public void during(ShaderProgram program, Runnable draw)
    {
        Holes holes = this.groups.isEmpty() ? null : this.holes();

        if (holes == null)
        {
            draw.run();

            return;
        }

        holes.begin(program, OverlayTexture.DEFAULT_UV);

        try
        {
            draw.run();
        }
        finally
        {
            holes.finish();
        }
    }

    /** @return the ones of all its groups, for what was written with it; {@code null} for none */
    public Holes toHoles()
    {
        return this.groups.isEmpty() ? null : this.holes();
    }

    private Holes holes()
    {
        List<HoleAmounts> amounts = new ArrayList<>();
        int[] overlays = new int[this.groups.size()];

        for (int i = 0; i < overlays.length; i++)
        {
            Group group = this.groups.get(i);

            amounts.add(group.quads().order().amounts(group.quads().box()));
            overlays[i] = group.overlay();
        }

        return new Holes(this.page.texture(), amounts, overlays);
    }

    /** @return the group of some quads, or -1 when there are too many already */
    private int groupOf(GeometryQuads.Apart quads, int overlay)
    {
        for (int i = this.groups.size() - 1; i >= 0; i--)
        {
            Group group = this.groups.get(i);

            if (group.overlay() == overlay && (group.quads() == quads || group.quads().order().isAsMany(quads.order())))
            {
                return i;
            }
        }

        if (this.groups.size() == HolePicture.MOST_GROUPS)
        {
            return -1;
        }

        this.groups.add(new Group(quads, overlay));

        return this.groups.size() - 1;
    }

    /** Whether no quad has holes. */
    public boolean isEmpty()
    {
        return this.groups.isEmpty();
    }

    /**
     * @param quads   what is done to some quads, with the next one of them set
     * @param overlay the one of the quad, or the light of a text, whose place in the vertices is taken
     * @return where the vertices of the quad are, or {@code null} when it has to be cut, as there is no room for it
     */
    public Spots spotsOf(GeometryQuads.Apart quads, int overlay)
    {
        this.page = this.page == null ? HolePage.current() : this.page;

        HolePage.Tile tile = this.page.of(quads);
        int group = tile == null ? -1 : this.groupOf(quads, overlay);

        return group < 0 ? null : new Spots(tile, HolePicture.groupBits(group));
    }

    /** @return the overlay of what was written for a group, for when it cannot have its holes */
    public int overlayOf(int group)
    {
        return this.groups.get(group).overlay();
    }

    /**
     * Takes the groups of a batch that was written to something else than a buffer, to be drawn from it.
     *
     * @return for each one of its groups, what its bits are here; {@code null} when they do not fit, or are on another page
     */
    public int[] take(HoleBatch other)
    {
        int[] bits = new int[other.groups.size()];

        this.page = this.groups.isEmpty() ? other.page : this.page;

        for (int i = 0; i < bits.length; i++)
        {
            int group = other.page == this.page ? this.groupOf(other.groups.get(i).quads(), other.groups.get(i).overlay()) : -1;

            if (group < 0)
            {
                return null;
            }

            bits[i] = HolePicture.groupBits(group);
        }

        return bits;
    }
}
