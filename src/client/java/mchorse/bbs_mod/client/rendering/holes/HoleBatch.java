package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;

/**
 * The holes of the quads that are written into one buffer. They can be of several limbs, and as many blocks are not gone in all of them: each one is a group, and each vertex says which one it is of.
 * Render thread only.
 */
public final class HoleBatch
{
    /** How long it is not looked again whether the program of a layer takes the holes: another pack or program can come. */
    private static final long TRY_AGAIN = 5_000_000_000L;

    /** What waits to be drawn, by its layer. */
    private static final Map<RenderType, HoleBatch> WAITING = new IdentityHashMap<>();
    /** What was found of each layer, for each kind of pass ({@link #pass}). */
    private static final Map<RenderType, Support[]> SUPPORTS = new WeakHashMap<>();
    private static final int PASSES = 4;
    /** No bits of a group. */
    private static final int NONE = -1;
    private static Holes drawing;

    /** What the quads of a layer do about the holes. */
    public enum Lane
    {
        /** They are drawn whole: nothing leaves the pixels out for them, or they are only seen right over what was drawn before (a glint), whose holes left no depth. */
        WHOLE,
        /** They say where they are on the page. */
        HOLED,
        /** The same, in the place of their light: a text has no overlay. */
        LIT
    }

    /** @param until when it has to be looked at again */
    private record Support(Lane lane, long until)
    {}

    /** @param quads some of its quads, or {@code null} for the one of all the quads that have how many are gone in their pictures */
    private record Group(GeometryQuads.Apart quads, int overlay)
    {
        private HoleAmounts amounts()
        {
            return this.quads == null ? HoleAmounts.BAKED : this.quads.order().amounts(this.quads.box());
        }

        private boolean has(GeometryQuads.Apart quads, int overlay)
        {
            return this.overlay == overlay && (this.quads == quads || this.quads != null && quads != null && this.quads.order().isAsMany(quads.order()));
        }
    }

    /**
     * Where the places of a batch are once another one took them.
     *
     * @param bits  the ones of each of its groups there
     * @param baked how many are gone for the groups that need it in their pictures, or {@code null} for the rest
     */
    public record Taken(HolePage from, HolePage to, int[] bits, HoleAmounts[] baked)
    {
        /** @return the place of a vertex there, or -1 when it has none: the quad is drawn whole */
        public int at(int u, int v)
        {
            int group = Spots.groupOf(u, v);

            return this.bits[group] == NONE ? NONE : this.to.placeOf(this.from, u, v, this.bits[group], this.baked[group]);
        }
    }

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

    private static void keep(RenderType layer, Lane lane, long until)
    {
        SUPPORTS.computeIfAbsent(layer, (key) -> new Support[PASSES])[pass()] = new Support(lane, until);
    }

    private static Lane look(RenderType layer)
    {
        String slot = HoleSources.slotOf(layer.format());

        if (slot == null)
        {
            return Lane.WHOLE;
        }

        /* The layers of the game bind its own framebuffer, and it can be asked in the middle of another one */
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        layer.setupRenderState();

        try
        {
            return !HoleScope.supports(RenderSystem.getShader()) ? Lane.WHOLE : slot.equals(HoleSources.LIGHT) ? Lane.LIT : Lane.HOLED;
        }
        finally
        {
            layer.clearRenderState();
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    public static Lane laneOf(RenderType layer)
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
    public static HoleBatch of(RenderType layer)
    {
        return WAITING.computeIfAbsent(layer, (key) -> new HoleBatch());
    }

    /** @return the holes the next draw of a layer has, when they are of something that has a picture of its own, or {@code null} */
    public static Holes ownOf(RenderType layer)
    {
        HoleBatch batch = WAITING.get(layer);

        return batch == null ? null : batch.own;
    }

    /** What was going to be drawn with a layer is not there any more. */
    public static void forget(RenderType layer)
    {
        WAITING.remove(layer);
    }

    /** Gives the next draw of a layer the holes of something that has a picture of its own. */
    public static void hold(RenderType layer, Holes holes)
    {
        of(layer).own = holes;
    }

    /**
     * Right before a buffer is drawn, with the program of its layer already set.
     *
     * @param format  the one of the vertices
     * @param another whether the program is not the one of the layer, but one that was put in its place
     */
    public static void begin(RenderType layer, VertexFormat format, boolean another)
    {
        HoleBatch batch = WAITING.isEmpty() ? null : WAITING.remove(layer);
        CompiledShaderProgram program = RenderSystem.getShader();

        end();

        if (batch == null || batch.own == null && batch.groups.isEmpty())
        {
            return;
        }

        if (!HoleScope.supports(program))
        {
            if (!another)
            {
                /* It was another one when it was looked at */
                keep(layer, Lane.WHOLE, System.nanoTime() + TRY_AGAIN);
            }

            return;
        }

        if (HoleScope.slotOf(program) != Attributes.OVERLAY_UV)
        {
            PlacedFormats.connect(format);
        }

        drawing = batch.own == null ? batch.holes() : batch.own;
        drawing.begin(program, OverlayTexture.NO_OVERLAY);
    }

    /** @return the holes of what is about to be drawn with a layer, for who draws it with another program before, or {@code null}. They stay for the layer */
    public static Holes holesOf(RenderType layer)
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
    public void during(CompiledShaderProgram program, Runnable draw)
    {
        Holes holes = this.groups.isEmpty() ? null : this.holes();

        if (holes == null)
        {
            draw.run();

            return;
        }

        holes.begin(program, OverlayTexture.NO_OVERLAY);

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

            amounts.add(group.amounts());
            overlays[i] = group.overlay();
        }

        return new Holes(this.page.texture(), amounts, overlays);
    }

    /**
     * @param quads {@code null} for the ones that have how many are gone in their pictures
     * @return the group of some quads. When there are too many it is the last one, which is of those; -1 when that one has another overlay
     */
    private int groupOf(GeometryQuads.Apart quads, int overlay)
    {
        for (int i = this.groups.size() - 1; i >= 0; i--)
        {
            if (this.groups.get(i).has(quads, overlay))
            {
                return i;
            }
        }

        if (quads != null && this.groups.size() >= HolePicture.MOST_GROUPS - 1)
        {
            return this.groupOf(null, overlay);
        }

        if (this.groups.size() == HolePicture.MOST_GROUPS)
        {
            return NONE;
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
     * @return where the vertices of the quad are, or {@code null} when there is no room for it, and it is drawn whole
     */
    public Spots spotsOf(GeometryQuads.Apart quads, int overlay)
    {
        this.page = this.page == null ? HolePage.open() : this.page;

        int group = this.groupOf(quads, overlay);
        HolePage.Tile tile = group < 0 ? null : this.page.of(quads);

        if (tile != null && this.groups.get(group).quads() == null)
        {
            tile = this.page.baked(tile, quads.order().amounts(quads.box()));
        }

        return tile == null ? null : new Spots(tile, HolePicture.groupBits(group));
    }

    /** @return the overlay of what was written for a group, for when it cannot have its holes */
    public int overlayOf(int group)
    {
        return this.groups.get(group).overlay();
    }

    /**
     * Takes the groups of a batch that was written to something else than a buffer, to be drawn from it.
     *
     * @param overlays what each overlay (or each light of a text) is here
     */
    public Taken take(HoleBatch other, IntUnaryOperator overlays)
    {
        int[] bits = new int[other.groups.size()];
        HoleAmounts[] baked = new HoleAmounts[bits.length];

        this.page = this.page == null ? other.page : this.page;

        for (int i = 0; i < bits.length; i++)
        {
            Group there = other.groups.get(i);
            int group = this.groupOf(there.quads(), overlays.applyAsInt(there.overlay()));

            bits[i] = group < 0 ? NONE : HolePicture.groupBits(group);
            baked[i] = group < 0 || there.quads() == null || this.groups.get(group).quads() != null ? null : there.amounts();
        }

        return new Taken(other.page, this.page, bits, baked);
    }
}
