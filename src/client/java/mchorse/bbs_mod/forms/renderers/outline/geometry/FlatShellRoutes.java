package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * Where the shells of a flat form (a billboard, an image, a video, an extruded texture, a framebuffer) are drawn when they are not as opaque as an opaque form: the same two routes the model
 * form has (see {@code ModelFormDrawPipeline}), for the flat forms.
 * <ul>
 *     <li><b>Faint</b> (under {@link #FAINT} of opacity, with a shader pack): the entity program of the pack drops what has so little opacity (its alpha test; measured in game with Complementary: a
 *     form is gone under about 0.157), so the outline vanished at once instead of fading. The shells of the group are queued for after the frame and drawn with the program of the mod, which has
 *     no such test.</li>
 *     <li><b>Translucent</b>, on an <b>opaque body</b> (a Color Alpha in the render layer of the shells only): drawn live they wrote depth (what is behind the outline was not drawn) or, with none, were
 *     painted over by whatever is drawn later. They go to the soft queue, sorted with the other soft forms and with no depth write. When the body is soft the whole draw is queued already, shells
 *     included, and they stay in it.</li>
 * </ul>
 * The shells that were queued apart are left out of the draw of the form (see {@link #unrouted}). Nothing is routed for a preview or a picking pass. Render thread only.
 */
public final class FlatShellRoutes
{
    /** The opacity under which the entity program of a shader pack drops what it draws. */
    public static final float FAINT = 0.17F;

    private FlatShellRoutes()
    {}

    /**
     * @return whether a faint outline under a shader pack is drawn after the frame (the setting {@code outline_faint_after_frame}, off by default): the route that makes it fade down to 0 but with
     *         the light and the bloom of the pack lost. Off, a faint outline goes at once where the program of the pack drops it, as the form itself does.
     */
    public static boolean faintAfterFrame()
    {
        return BBSSettings.outlineFaintAfterFrame != null && BBSSettings.outlineFaintAfterFrame.get();
    }

    /**
     * The opacity under which the glint over the shells is left out with a shader pack: where the base form itself is gone. The author read it in game: #1a (0.102) is the last visible, #19
     * (0.098) and under is invisible, so the limit is 0.1 (the alpha test of the game).
     */
    private static final float PACK_DROPS = 0.1F;

    /**
     * @return whether the glint over the shells of an outline of this opacity is left out: with a shader pack and the route after the frame off, the faces of the outline are dropped by the
     *         program of the pack under {@link #PACK_DROPS}, and the glint, which has its own program and no such test, stayed on faces that were gone
     */
    public static boolean dropsFaint(float opacity)
    {
        return opacity < PACK_DROPS && VanillaFormColorPass.usesPack() && !faintAfterFrame();
    }

    /** @return the opacity to give the glint over the shells: 0 (nothing) where {@link #dropsFaint} says the faces under it are gone */
    public static float shellGlint(float opacity)
    {
        return dropsFaint(opacity) ? 0F : opacity;
    }

    /** What identifies a group of shells in a draw: the render layers they belong to ({@code null} when the draw does not tell them apart) and their opacity. */
    public record Key(RenderLayerSet membership, float opacity)
    {
        public static Key of(ShellGroupPasses.Pass pass)
        {
            return new Key(pass.membership(), pass.opacity());
        }
    }

    /**
     * Queues the groups of shells that are faint or translucent apart from the draw of the form.
     *
     * @param bodyOpacity the opacity the quad is drawn with
     * @param distance    the squared distance the queue sorts the shells by (only asked when they are queued)
     * @param color       draws the colour of the shells of a group
     * @param glint       draws the glint over them
     * @return the groups that were queued, which the draw of the form leaves out
     */
    public static Set<Key> route(Form form, ColorPassPlan wholePlan, float formOpacity, float bodyOpacity, GlintTable shellGlint, boolean ui, boolean picking, DoubleSupplier distance, Consumer<ShellGroupPasses.Pass> color, Consumer<ShellGroupPasses.Pass> glint)
    {
        Set<Key> routed = new HashSet<>();

        /* A preview and picking draw as they always did; a replay of a queue does not queue again */
        if (ui || picking || BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return routed;
        }

        /* A form with no outline has nothing to route */
        OutlineGeometryTable table = OutlineGeometryModifiers.wholeTableOf(form);

        if (table == null || table.isEmpty())
        {
            return routed;
        }

        boolean bodyOpaque = bodyOpacity >= 0.999F;

        ShellGroupPasses.each(form, wholePlan, formOpacity, bodyOpacity, shellGlint, (pass) ->
        {
            float opacity = pass.opacity();

            if (opacity <= 0F || opacity >= 0.999F)
            {
                return;
            }

            /* The draw of the group, with the render layers it belongs to in scope again (it runs later) */
            Runnable run = () ->
            {
                Runnable draw = () ->
                {
                    color.accept(pass);
                    glint.accept(pass);
                };

                if (pass.membership() == null)
                {
                    draw.run();
                }
                else
                {
                    OutlineGeometryModifiers.onlyMembership(pass.membership(), draw);
                }
            };
            boolean queued;

            if (opacity < FAINT && faintAfterFrame() && OutlineAfterComposite.usesPackProgram())
            {
                queued = SoftFlatDraw.deferPostComposite(false, false, true, distance, () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineAfterComposite.run(run))));
            }
            else if (bodyOpaque)
            {
                queued = BBSModClient.getSoftTransparency().getGate().shouldDefer(opacity, false, false) && SoftFlatDraw.tryDefer(opacity, false, false, false, distance, run);
            }
            else
            {
                queued = false;
            }

            if (queued)
            {
                routed.add(Key.of(pass));
            }
        });

        return routed;
    }

    /** @return the draw of a group of shells that skips the groups that were queued apart */
    public static Consumer<ShellGroupPasses.Pass> unrouted(Set<Key> routed, Consumer<ShellGroupPasses.Pass> draw)
    {
        return (pass) ->
        {
            if (!routed.contains(Key.of(pass)))
            {
                draw.accept(pass);
            }
        };
    }
}
