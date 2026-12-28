package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.LinkResolver;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tells why the anchor or the link of a keyframe cannot be followed. The chain is read from their tracks at the tick of the keyframe, as two
 * replays can hold each other at different times, and the bones from the forms that are loaded, without evaluating that tick.
 */
public final class AnchorTargetCheck implements AnchorResolver.Source
{
    private final AnchorKeyframeEdit.Context context;
    private final float tick;
    private final Map<Integer, AnchorResolver.Node> nodes = new HashMap<>();

    private AnchorTargetCheck(AnchorKeyframeEdit.Context context, float tick)
    {
        this.context = context;
        this.tick = tick;
    }

    /** The message to show, or {@code null} when the anchor can be followed. */
    public static IKey problem(AnchorKeyframeEdit.Context context, Anchor anchor, float tick)
    {
        AnchorResolver.Result result = AnchorResolver.resolve(new AnchorTargetCheck(context, tick), new ActorHold(anchor.copy()), new Matrix4f(), context.owner());

        return switch (result.status())
        {
            case RESOLVED, UNATTACHED -> null;
            case MISSING_ACTOR -> UIKeys.ANCHOR_INVALID;
            case MISSING_ATTACHMENT -> UIKeys.ANCHOR_MISSING_ATTACHMENT;
            case CYCLE -> UIKeys.ANCHOR_CYCLE;
            case SINGULAR -> UIKeys.ANCHOR_SINGULAR;
        };
    }

    /** The message to show, or {@code null} when the link can be followed. */
    public static IKey problem(AnchorKeyframeEdit.Context context, ActorLink link, float tick)
    {
        if (link.actor == ActorLink.NO_ACTOR)
        {
            return UIKeys.FILM_REPLAY_LINK_EMPTY;
        }

        AnchorTargetCheck source = new AnchorTargetCheck(context, tick);
        AnchorResolver.Node owner = source.node(context.owner());

        if (owner == null)
        {
            return null;
        }

        return switch (LinkResolver.check(source, owner.hold(), link, context.owner()))
        {
            case RESOLVED, UNATTACHED -> null;
            case MISSING_ACTOR -> UIKeys.FILM_REPLAY_LINK_INVALID;
            case MISSING_ATTACHMENT -> UIKeys.ANCHOR_MISSING_ATTACHMENT;
            case CYCLE -> UIKeys.FILM_REPLAY_LINK_CYCLE;
            case SINGULAR -> UIKeys.ANCHOR_SINGULAR;
        };
    }

    /** Always the same for an actor, as the links that are followed are known by themselves. */
    @Override
    public AnchorResolver.Node node(int index)
    {
        return this.nodes.computeIfAbsent(index, this::createNode);
    }

    private AnchorResolver.Node createNode(int index)
    {
        List<Replay> replays = this.context.film().replays.getList();
        Form form = this.form(index);

        if (form == null || index >= replays.size())
        {
            return null;
        }

        Replay replay = replays.get(index);
        Anchor anchor = this.read(replay, form.anchor);
        ActorLinks links = new ActorLinks(this.read(replay, form.linkTurn), this.read(replay, form.linkPlace), this.read(replay, form.linkLook), this.read(replay, form.linkSize));

        return new AnchorResolver.Node(new Matrix4f(), new ActorHold(anchor, 0F, links));
    }

    @SuppressWarnings("unchecked")
    private <T> T read(Replay replay, BaseKeyframeFactoryValue<T> value)
    {
        KeyframeChannel<?> channel = replay.properties.properties.get(value.getId());
        float local = replay.looping.get() > 0 ? this.tick % replay.looping.get() : this.tick;

        return channel == null || channel.isEmpty() || channel.getFactory() != value.getFactory() ? value.getOriginalValue() : (T) channel.interpolate(local);
    }

    @Override
    public Matrix4f attachment(int index, String path)
    {
        return FormUtilsClient.collectMatrices(this.form(index), this.context.entities().get(index), 0F).get(path).attachment();
    }

    private Form form(int index)
    {
        IEntity entity = this.context.entities().get(index);

        return entity == null ? null : entity.getForm();
    }
}
