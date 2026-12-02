package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Where the forms of a replay stand at the ticks a wave takes its layout from, in the space the rest layout of
 * {@link TextureWaveSpaces} uses: the film is evaluated at the tick on private copies, once, and kept until the film is edited.
 */
final class TexturePoseSnapshots
{
    private static final int KEPT = 32;

    private record Key(Replay replay, Form form, float tick)
    {
        /* By identity: the values of a film compare their whole data */
        @Override
        public boolean equals(Object other)
        {
            return other instanceof Key key && key.replay == this.replay && key.form == this.form && key.tick == this.tick;
        }

        @Override
        public int hashCode()
        {
            return 31 * (31 * System.identityHashCode(this.replay) + System.identityHashCode(this.form)) + Float.hashCode(this.tick);
        }
    }

    private final Map<Key, Map<String, Matrix4f>> layouts = new LinkedHashMap<>(KEPT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Map<String, Matrix4f>> eldest)
        {
            return this.size() > KEPT;
        }
    };

    private final IValueListener edited = (value, flag) -> this.layouts.clear();
    private Film watched;
    private boolean sampling;

    void clear()
    {
        this.layouts.clear();
    }

    /**
     * @return where the model space of each form below {@code root} stands in the one of {@code root} at the snapshot, by chain of
     * body parts; empty when it cannot be told, which is the case of the passes the sampling itself makes
     */
    Map<String, Matrix4f> layout(Form root, PoseSnapshot snapshot)
    {
        if (this.sampling)
        {
            return Map.of();
        }

        Replay replay = snapshot.replay();

        this.watch(replay);

        Key key = new Key(replay, root, snapshot.tick());
        Map<String, Matrix4f> layout = this.layouts.get(key);

        if (layout == null)
        {
            layout = this.sample(root, replay, snapshot.tick());
            this.layouts.put(key, layout);
        }

        return layout;
    }

    private void watch(Replay replay)
    {
        Film film = replay.getParent() instanceof Replays replays && replays.getParent() instanceof Film found ? found : null;

        if (film == this.watched)
        {
            return;
        }

        if (this.watched != null)
        {
            this.watched.removePostCallback(this.edited);
        }

        this.layouts.clear();
        this.watched = film;

        if (film != null)
        {
            film.postCallback(this.edited);
        }
    }

    private Map<String, Matrix4f> sample(Form root, Replay replay, float tick)
    {
        Form top = root;

        while (top.getParentForm() != null)
        {
            top = top.getParentForm();
        }

        String[] own = chainOf(top, root, "", "");

        if (own == null)
        {
            return Map.of();
        }

        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        /* The pass that asks is in the middle of its stack: the rules of the tick it is at are put back */
        ModifierOverrides rules = maps.getEvaluationOverrides();

        this.sampling = true;

        try
        {
            MatrixCache matrices = FilmAnchorSampler.posedMatrices(replay, tick, MinecraftClient.getInstance().world);
            Map<String, Matrix4f> layout = new HashMap<>();
            Matrix4f owner = space(matrices, root, own[1]);

            if (owner != null)
            {
                place(layout, matrices, root, "", own[1], owner.invert());
            }

            return layout;
        }
        catch (RuntimeException e)
        {
            /* A tick that cannot be evaluated leaves the wave on the rest layout */
            e.printStackTrace();

            return Map.of();
        }
        finally
        {
            this.sampling = false;
            maps.setEvaluationOverrides(rules);
        }
    }

    /** The chain of uids and the path of indices from {@code form} to {@code wanted}, or {@code null}. */
    private static String[] chainOf(Form form, Form wanted, String chain, String path)
    {
        if (form == wanted)
        {
            return new String[] {chain, path};
        }

        int i = 0;

        for (BodyPart part : form.parts.getAllTyped())
        {
            String[] found = part.getForm() == null ? null
                : chainOf(part.getForm(), wanted, LimbTarget.childPrefix(chain, part.getUid()), StringUtils.combinePaths(path, String.valueOf(i)));

            if (found != null)
            {
                return found;
            }

            i += 1;
        }

        return null;
    }

    /** The model space of the form at a path of the matrices: a model is drawn a half turn away from its form. */
    private static Matrix4f space(MatrixCache matrices, Form form, String path)
    {
        Matrix4f matrix = matrices.get(path).matrix();

        if (matrix == null)
        {
            return null;
        }

        Matrix4f space = new Matrix4f(matrix);

        return form instanceof ModelForm ? space.rotateY((float) Math.PI) : space;
    }

    private static void place(Map<String, Matrix4f> layout, MatrixCache matrices, Form form, String chain, String path, Matrix4f toOwner)
    {
        Matrix4f space = space(matrices, form, path);

        if (space == null)
        {
            return;
        }

        layout.put(chain, new Matrix4f(toOwner).mul(space));

        if (form instanceof FramebufferForm)
        {
            return;
        }

        int i = 0;

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                place(layout, matrices, part.getForm(), LimbTarget.childPrefix(chain, part.getUid()), StringUtils.combinePaths(path, String.valueOf(i)), toOwner);
            }

            i += 1;
        }
    }
}
