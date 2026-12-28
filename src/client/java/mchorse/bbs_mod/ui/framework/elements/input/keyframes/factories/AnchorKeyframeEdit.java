package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorResolver;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import io.netty.util.collection.IntObjectMap;

/** Validates destination changes and rebases a keyframe as one undoable Value edit. */
public final class AnchorKeyframeEdit
{
    public record Context(Film film, IntObjectMap<IEntity> entities, int owner)
    {
        public AnchorResolver.Source sample(float tick)
        {
            IEntity entity = this.entities.get(this.owner);
            return new FilmAnchorSampler(this.film, tick, entity == null ? null : entity.getWorld(), this.owner);
        }
    }

    private AnchorKeyframeEdit()
    {}

    public static int owner(Keyframe<Anchor> keyframe, UIFilmPanel panel)
    {
        for (BaseValue value = keyframe; value != null; value = value.getParent())
        {
            if (value instanceof Replay replay && panel != null && panel.getData() != null)
            {
                return panel.getData().replays.getList().indexOf(replay);
            }
        }
        return Anchor.NO_ATTACHMENT;
    }

    public static boolean change(Keyframe<Anchor> keyframe, UIFilmPanel panel, Anchor next, boolean keepWorld)
    {
        return change(keyframe, context(keyframe, panel), next, keepWorld);
    }

    public static Context context(Keyframe<Anchor> keyframe, UIFilmPanel panel)
    {
        int owner = owner(keyframe, panel);
        return owner == Anchor.NO_ATTACHMENT || panel == null || panel.getData() == null ? null
            : new Context(panel.getData(), panel.getController().getEntities(), owner);
    }

    public static boolean change(Keyframe<Anchor> keyframe, Context context, Anchor next, boolean keepWorld)
    {
        if (context == null)
        {
            return false;
        }
        return change(keyframe, context.sample(keyframe.getTick()), context.owner(), next, keepWorld);
    }

    public static boolean change(Keyframe<Anchor> keyframe, IntObjectMap<IEntity> entities, int owner, Anchor next, boolean keepWorld)
    {
        IEntity entity = entities.get(owner);
        if (entity == null)
        {
            return false;
        }
        return change(keyframe, new FilmAnchorResolver(entities, 0D, 0D, 0D, 0F), owner, next, keepWorld);
    }

    public static boolean change(Keyframe<Anchor> keyframe, AnchorResolver.Source source, int owner, Anchor next, boolean keepWorld)
    {
        AnchorResolver.Node node = source.node(owner);
        if (node == null)
        {
            return false;
        }
        Matrix4f base = node.matrix();
        next = next.copy();
        if (next.world)
        {
            return false;
        }
        next.offset.identity();
        AnchorResolver.Result target = AnchorResolver.resolve(source, node.hold().with(next), base, owner);
        if (!target.valid())
        {
            return false;
        }
        if (keepWorld)
        {
            AnchorResolver.Result previous = AnchorResolver.resolve(source, node.hold().with(keyframe.getValue().copy()), base, owner);
            if (!previous.valid())
            {
                return false;
            }
            Matrix4f offset = AnchorResolver.rebase(previous.matrix(), target.matrix());
            if (offset == null)
            {
                return false;
            }
            next.offset.set(offset);
        }
        keyframe.setValue(next, true);
        return true;
    }

    public static boolean release(Keyframe<Anchor> keyframe, UIFilmPanel panel)
    {
        return release(keyframe, context(keyframe, panel));
    }

    public static boolean release(Keyframe<Anchor> keyframe, Context context)
    {
        if (context == null)
        {
            return false;
        }
        return release(keyframe, context.sample(keyframe.getTick()), context.owner());
    }

    public static boolean release(Keyframe<Anchor> keyframe, AnchorResolver.Source source, int owner)
    {
        AnchorResolver.Node node = source.node(owner);
        if (node == null)
        {
            return false;
        }
        AnchorResolver.Result result = AnchorResolver.resolve(source, node.hold().with(keyframe.getValue().copy()), node.matrix(), owner);
        if (!result.valid())
        {
            return false;
        }
        Anchor next = new Anchor();
        next.instant = true;
        next.fix(result.matrix(), source.origin().add(result.matrix().getTranslation(new Vector3f())));
        keyframe.setValue(next, true);
        return true;
    }
}
