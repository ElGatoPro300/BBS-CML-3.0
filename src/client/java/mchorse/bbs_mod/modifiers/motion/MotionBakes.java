package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesTable;
import mchorse.bbs_mod.modifiers.trail.CopyAdapters;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyMotion;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailLimbTravel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

/**
 * Keeps where the forms of an actor are drawn while some modifier follows their motion, and gives it to them. Whoever draws an actor asks for the
 * {@link #window}, opens the draw with {@link #begin} and closes it with {@link #end}; the renderers record in between, and only then
 * {@link #source} has something to say: a draw nobody opened (a thumbnail, the picking, the inventory) sees a form that is still. Render thread only.
 */
public final class MotionBakes
{
    /** Blocks: how far the present that was worked out may be from the one that is drawn. */
    private static final double AGREES = 0.5D;
    /** Ticks: with more than this from one frame to the next what was drawn is not enough, and all of the past is worked out. */
    private static final double PASSED = 1D;

    private MotionBakes()
    {}

    /** The one of {@link #drawnWindow}, and 0 at least when a generator of copies asks how far the limbs went: how far back that is, its copies say. */
    public static float window(Form root)
    {
        float window = drawnWindow(root);

        return window < 0F && ModifiersFeatures.isEnabled() && (measures(root, root.modifierPlayback.getMaps()) || measures(root.modifierPlayback.getContextModifiers(), root.modifierPlayback.getMaps())) ? 0F : window;
    }

    private static boolean measures(Form form, ModifierKeyframeMaps maps)
    {
        return measures(form.modifiers, maps) || form.parts.getAllTyped().stream().anyMatch((part) -> part.getForm() != null && measures(part.getForm(), maps));
    }

    private static boolean measures(ModifierStack stack, ModifierKeyframeMaps maps)
    {
        return stack != null && stack.getAllTyped().stream().anyMatch((modifier) -> modifier instanceof CopyGenerator generator && generator.keepsLimbs(maps));
    }

    /**
     * How far back the motion of an actor is needed to draw it, in ticks, by what changes its shape and by its lines: the longest window of its tree, as a body part goes along with what it hangs from and its own
     * table does not say so. 0 when only where it is now matters, under 0 when nothing asks. Its frames have to be armed.
     */
    public static float drawnWindow(Form root)
    {
        if (!ModifiersFeatures.isEnabled() || !follows(root) && !follows(root.modifierPlayback.getContextModifiers()))
        {
            return -1F;
        }

        float[] window = {-1F};

        walk(root, (form, bake) ->
        {
            GeometryTable shapes = ModifierFrameTables.of(form).get(GeometryTable.CAPABILITY);
            MotionLinesTable lines = ModifierFrameTables.of(form).get(MotionLinesTable.CAPABILITY);

            window[0] = Math.max(window[0], shapes == null ? -1F : shapes.motionWindow());
            window[0] = Math.max(window[0], lines == null ? -1F : lines.motionWindow());
        });

        return window[0];
    }

    /** Whether there is a modifier that follows the motion at all, so the tables of the rest of the forms are not made before their time. */
    private static boolean follows(Form form)
    {
        if (follows(form.modifiers))
        {
            return true;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && follows(part.getForm()))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean follows(ModifierStack stack)
    {
        if (stack != null)
        {
            for (Modifier modifier : stack.getAllTyped())
            {
                if (modifier instanceof MotionModifier)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** Forgets the past of a tree nothing asks about any more. */
    public static void forget(Form root)
    {
        walk(root, (form, bake) ->
        {
            if (!bake.isEmpty())
            {
                bake.clear();
            }
        });
    }

    /**
     * What moves the actor may have been changed. In a film that stands still, what was drawn is not where the actor comes from any more. In one that goes on
     * it was seen like that, and what comes next is drawn with the change (a recording changes its replay in every tick).
     */
    public static void edited(Form root, Object edition, double now)
    {
        MotionBake bake = bake(root);

        if (bake != null && !edition.equals(bake.edition))
        {
            boolean still = bake.actor.isLast(now);

            walk(root, (form, each) ->
            {
                each.clearEvaluated();

                if (still)
                {
                    each.clearDrawn();
                }
            });

            bake.edition = edition;
        }
    }

    /**
     * The moments that have to be known for some windows, from the oldest to the present.
     *
     * @param scene with the moment the past can start at
     */
    public static Collection<Double> moments(Form root, MotionScene scene, float... asked)
    {
        TreeSet<Double> moments = new TreeSet<>();
        Set<Float> windows = details(root);

        for (float window : asked)
        {
            windows.add(window);
        }

        walk(root, (form, bake) ->
        {
            FormMotion motion = motion(form, scene);
            List<String> bones = scene.holds(form).timeline().isEmpty() ? List.of() : FormUtilsClient.getBones(form);

            windows.forEach((each) -> motion.collect(each, bones, moments));
        });

        if (scene.film())
        {
            moments.addAll(MotionTrack.ticks(moments.first(), moments.last()));
        }

        return moments;
    }

    /** What the modifiers of a tree need to know in detail, in ticks: a longer window, of the same one or of another, has its moments further apart. */
    private static Set<Float> details(Form root)
    {
        Set<Float> details = new TreeSet<>();

        walk(root, (form, bake) ->
        {
            GeometryTable shapes = ModifierFrameTables.of(form).get(GeometryTable.CAPABILITY);
            MotionLinesTable lines = ModifierFrameTables.of(form).get(MotionLinesTable.CAPABILITY);

            if (shapes != null)
            {
                shapes.entries().stream().map((entry) -> entry.effect().motionDetail()).filter((detail) -> detail > 0F).forEach(details::add);
            }

            if (lines != null)
            {
                lines.entries().stream().map((entry) -> entry.all().motion().reach()).filter((detail) -> detail > 0F).forEach(details::add);
            }
        });

        return details;
    }

    /** Whether what was drawn is enough to go back to a moment. */
    public static boolean reaches(Form root, double start, double now)
    {
        MotionBake bake = bake(root);
        boolean[] reaches = {bake != null && bake.actor.reaches(start, now)};

        if (reaches[0])
        {
            walk(root, (form, each) -> reaches[0] &= each.places.tells(start));
        }

        return reaches[0];
    }

    /** Takes a moment that was worked out for the actor; its forms give theirs with {@link FormRenderer#evaluateMotion}. */
    public static void evaluate(Form root, double time, ActorPlace place)
    {
        MotionBake bake = bake(root);

        if (bake != null)
        {
            bake.actor.evaluate(time, place);
        }
    }

    /**
     * Makes room for the moments that are going to be worked out, and keeps the ones there are: when the film goes on most of them were asked for a frame ago.
     *
     * @param moments the ones that are needed
     * @param now     the present, always needed as it is
     * @param passing whether what is worked out is only good for the present (the actor goes with something that has no past)
     * @return the ones that are missing, from the oldest to the newest
     */
    public static Collection<Double> missing(Form root, TreeSet<Double> moments, double now, boolean passing)
    {
        MotionBake bake = bake(root);

        if (bake == null)
        {
            return List.of();
        }

        if (passing && bake.evaluatedAt != now)
        {
            walk(root, (form, each) -> each.clearEvaluated());
        }

        boolean present = bake.evaluatedAt == now;

        walk(root, (form, each) -> each.keepEvaluated(moments.first(), moments.last()));
        bake.evaluatedAt = now;

        TreeSet<Double> missing = new TreeSet<>();

        for (double moment : moments)
        {
            /* What is around a whole tick does not tell it: it may have stopped there */
            boolean whole = moment == Math.rint(moment);
            boolean[] known = {(moment != now || present) && (!whole || bake.actor.hasEvaluated(moment))};

            walk(root, (form, each) -> known[0] = known[0] && (whole ? each.places.hasEvaluated(moment) : each.places.isEvaluated(moment)));

            if (!known[0] || !bake.actor.isEvaluated(moment))
            {
                missing.add(moment);
            }
        }

        return missing;
    }

    /**
     * The whole ticks that went by since the last frame. What was drawn before and after one says that something that stopped there went on for a while, or stopped before, by where the frames fell: its
     * copies were another ones each time it was played.
     *
     * @return none when the film stands still, jumped, or nothing was drawn
     */
    public static List<Double> passed(Form root, double now)
    {
        MotionBake bake = bake(root);
        double last = bake == null ? Double.NaN : bake.actor.lastDrawn();

        return now > last && now - last <= PASSED ? MotionTrack.ticks(last, now) : List.of();
    }

    /** What was worked out for some moments since the last frame, the present among them, goes with what was drawn when it can be trusted ({@link #agrees}). */
    public static void join(Form root, Collection<Double> moments, double now, ActorPlace place)
    {
        MotionBake bake = bake(root);

        if (bake == null || !agrees(root, now, place))
        {
            return;
        }

        bake.evaluatedAt = now;

        for (double moment : moments)
        {
            walk(root, (form, each) -> each.join(moment, !isSimulated(form)));
        }
    }

    /** Whether the bones of a form are moved by the physics, which cannot be worked out for a moment. */
    private static boolean isSimulated(Form form)
    {
        return form instanceof ModelForm model && model.bones.getAll().stream().anyMatch((value) -> value instanceof FormBone bone && bone.hasPhysicsChain());
    }

    /** Whether the present that was worked out is where the actor is drawn: it is not when something else moves it (a player that controls it). */
    public static boolean agrees(Form root, double now, ActorPlace place)
    {
        MotionBake bake = bake(root);
        ActorPlace worked = bake == null ? null : bake.actor.at(now, true, true);

        return worked != null && worked.position().distance(place.position()) <= AGREES;
    }

    /**
     * The next draws of the actor, until {@link #end}, are the ones of the scene.
     *
     * @param window the one of {@link #window}
     */
    public static void begin(Form root, MotionScene scene, ActorPlace place, float window)
    {
        MotionBake bake = bake(root);

        if (bake == null)
        {
            return;
        }

        /* A hold before the window has to be there whole, of any form of the tree */
        float[] lag = {0F};

        walk(root, (form, each) -> lag[0] = Math.max(lag[0], scene.lag(form)));

        double keep = window + 2D * lag[0] + 2D + bake.copies;

        bake.copies = 0D;

        walk(root, (form, each) -> each.arm(scene.now(), keep));
        bake.actor.draw(scene.now(), place, keep);
        bake.scene = scene.evaluated() ? scene : scene.withPast(Math.max(scene.first(), bake.actor.firstDrawn(scene.now())), false);
    }

    /**
     * The next draw of the actor, until {@link #end}, is a copy that shows the moment of the scene. It is not kept: the copies are drawn from what is known of
     * the actor, which is drawn after them.
     */
    public static void beginCopy(Form root, MotionScene scene)
    {
        MotionBake bake = bake(root);

        if (bake != null)
        {
            bake.scene = known(bake, scene);
        }
    }

    /** The scene with the past there is of it. When that is what was drawn, its present is the last frame if this one was not drawn yet. */
    private static MotionScene known(MotionBake bake, MotionScene scene)
    {
        if (scene.evaluated())
        {
            return scene;
        }

        MotionScene at = scene.at(bake.actor.drawnTime(scene.now()));

        return at.withPast(Math.max(at.first(), bake.actor.firstDrawn(at.now())), false);
    }

    /**
     * How far some bones of the forms of an actor went, before it is drawn.
     *
     * @param window      how far back to look, in ticks
     * @param frame       which motion counts
     * @param cutDistance see {@link TrailLimbTravel#of}
     * @param clock       how much later the clock of its copies is than the one of the scene
     * @return {@code null} when it is not known
     */
    public static TrailAxis travel(Form root, MotionScene scene, float window, Map<Form, Set<String>> bones, MotionFrame frame, double cutDistance, double clock)
    {
        MotionBake bake = bake(root);

        if (bake == null)
        {
            return null;
        }

        MotionScene known = known(bake, scene);

        List<TrailAxis> travels = new ArrayList<>();

        bones.forEach((form, limbs) ->
        {
            TrailAxis travel = TrailLimbTravel.of(motion(form, known).samples(window), limbs, frame, known.now() + clock, cutDistance);

            if (travel != null)
            {
                travels.add(travel);
            }
        });

        return TrailLimbTravel.furthest(travels);
    }

    /**
     * What is known of how an actor moves, before it is drawn, for its copies to show only what does.
     *
     * @param clock how much later the clock of the copies is than the one of the scene
     */
    public static CopyMotion moves(Form root, MotionScene scene, double clock)
    {
        MotionBake bake = bake(root);

        return bake == null ? null : new CopyMotion()
        {
            @Override
            public MotionSource source(Form form, double time)
            {
                return motion(form, known(bake, scene.at(time - clock)));
            }

            @Override
            public MotionShape shape(Form form)
            {
                MotionBake own = bake(form);

                if (own != null)
                {
                    own.measured = true;
                }

                return own != null && own.shape != null ? own.shape : MotionShape.unknown(FormUtilsClient.getBones(form), (bone) -> CopyAdapters.BONES.above(form, bone));
            }

            @Override
            public boolean facesCamera(Form form)
            {
                MotionBake own = bake(form);

                return own != null && own.facing;
            }
        };
    }

    /** Whether the draw of an actor that is open has to measure one of its forms. */
    public static boolean isMeasured(Form form)
    {
        MotionBake bake = bake(form);

        return bake != null && bake.measured && bake.isArmed();
    }

    /** A form is measured, once it is posed; it is only noted when {@link #isMeasured}. */
    public static void measure(Form form, GeometrySource source, boolean facing)
    {
        MotionBake bake = bake(form);

        if (bake != null)
        {
            bake.measure(source, facing);
        }
    }

    /** The copies of the actor look this far back, in ticks, besides their window: its next draw keeps that much. */
    public static void reach(Form root, double ticks)
    {
        MotionBake bake = bake(root);

        if (bake != null)
        {
            bake.copies = Math.max(0D, ticks);
        }
    }

    public static void end(Form root)
    {
        walk(root, (form, bake) -> bake.disarm());
    }

    /** @return a draw of the form that sees the motion there is now, even if it runs once the one of its actor is over */
    public static Runnable carry(Form form, Runnable draw)
    {
        MotionBake bake = bake(root(form));
        MotionScene scene = bake == null ? null : bake.scene;

        return scene == null ? draw : () ->
        {
            MotionScene before = bake.scene;

            bake.scene = scene;

            try
            {
                draw.run();
            }
            finally
            {
                bake.scene = before;
            }
        };
    }

    /** A body part is about to be drawn, or worked out. */
    public static void hang(Form form, Transform transform)
    {
        MotionBake bake = bake(form);

        if (bake != null && bake.isArmed())
        {
            bake.hang(transform.createMatrix());
        }
    }

    /** Where a form comes from, for the draw that is open; {@link MotionSource#STILL} when there is none. */
    public static MotionSource source(Form form)
    {
        MotionBake bake = bake(root(form));

        return bake == null || bake.scene == null ? MotionSource.STILL : motion(form, bake.scene);
    }

    /** From what hangs from a bone of a form to its root, as it was drawn last: it can be asked for before the form is drawn. */
    public static Matrix4f hold(Form form, String bone)
    {
        MotionBake root = bake(root(form));
        MotionBake bake = bake(form);
        FormPlace place = root == null || root.scene == null || bake == null ? null : bake.places.latest(root.scene.now(), root.scene.evaluated());

        return (place == null ? FormPlace.NEUTRAL : place).hold(bone);
    }

    private static FormMotion motion(Form form, MotionScene scene)
    {
        List<FormMotion.Link> links = new ArrayList<>();
        Form at = form;
        BodyPart part = partOf(at);

        while (part != null)
        {
            links.add(0, link(at, part.bone.get(), scene));
            at = part.getManager().getOwner();

            /* What moves in the image of a framebuffer is what is in it, and not the image */
            if (at instanceof FramebufferForm)
            {
                links.add(0, new FormMotion.Link("", MotionHolds.NONE, (time, held) -> FormPlace.NEUTRAL));

                return new FormMotion(scene.now(), scene.first(), null, (time, held) -> ActorPlace.REST, links, scene.film());
            }

            part = partOf(at);
        }

        links.add(0, link(at, "", scene));

        MotionBake root = bake(at);
        MotionPast<ActorPlace> actor = (time, held) -> root == null ? null : root.actor.at(time, held, scene.evaluated());

        return new FormMotion(
            scene.now(), scene.first(), scene.holds(at).actor(scene.film()), scene.copy() == null ? actor : scene.copy().of(actor, scene.now()), links, scene.film()
        );
    }

    private static FormMotion.Link link(Form form, String bone, MotionScene scene)
    {
        MotionBake bake = bake(form);

        return new FormMotion.Link(bone, scene.holds(form), (time, held) -> bake == null ? null : bake.places.at(time, held, scene.evaluated()));
    }

    private static BodyPart partOf(Form form)
    {
        return form.getParent() instanceof BodyPart part && part.getManager() != null && part.getManager().getOwner() != null ? part : null;
    }

    private static Form root(Form form)
    {
        Form root = form;

        for (BodyPart part = partOf(root); part != null; part = partOf(root))
        {
            root = part.getManager().getOwner();
        }

        return root;
    }

    private static MotionBake bake(Form form)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        return renderer == null ? null : renderer.motion;
    }

    private static void walk(Form form, BiConsumer<Form, MotionBake> visitor)
    {
        MotionBake bake = bake(form);

        if (bake != null)
        {
            visitor.accept(form, bake);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                walk(part.getForm(), visitor);
            }
        }
    }
}
