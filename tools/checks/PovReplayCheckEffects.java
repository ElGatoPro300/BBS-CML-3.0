import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public final class PovReplayCheckEffects
{
    public static void verify()
    {
        Replay replay = new Replay("effects");
        PovScreenEffectClip effect = new PovScreenEffectClip();
        effect.type.set("underwater");
        effect.tick.set(10);
        effect.duration.set(40);
        effect.intensity.insert(0F, 0.25F);
        effect.intensity.insert(20F, 0.75F);
        effect.phase.insert(0F, 100F);
        effect.phase.insert(20F, 120F);
        effect.block.insert(0F, "minecraft:stone");
        effect.texture.insert(0F, Link.assets("test.png"));
        replay.pov.actions.addClip(effect);
        replay.pov.recordScreenEffects.set(false);
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        PovScreenEffectClip copy = loaded.pov.actions.getClips(PovScreenEffectClip.class).getFirst();
        require(copy.type.get().equals(effect.type.get()), "The POV clip factory replaced the screen-effect type");
        require(!loaded.pov.recordScreenEffects.get() && copy.block.getFactory() == KeyframeFactories.BLOCK_SNAPSHOT
            && copy.texture.interpolate(0F).equals(Link.assets("test.png")), "Effect capture flag and typed block/resource tracks must survive serialization");
        require(copy.strength(9F) == 0F && copy.strength(50F) == 0F && copy.strength(10F) == 0.25F, "Effect activation leaked outside its interval");
        PovScreenEffectClip suffix = (PovScreenEffectClip) effect.breakDown(10);
        suffix.tick.set(20);
        require(suffix.phase.interpolate(suffix.sourceTick(30F)) == 120F, "Split effects lost source animation time");
        copy.intensity.insert(0F, 0F);
        require(effect.intensity.interpolate(0F) == 0.25F, "Copied effects aliased their source");
        loaded.pov.shift(20F);
        require(copy.tick.get() == 30 && copy.phase.interpolate(copy.sourceTick(50F)) == 120F,
            "Replay shifts must move effect intervals without shifting their local animation twice");
        require(PovEffectMath.portalAlpha(0F) == 0F && PovEffectMath.portalAlpha(0.5F) == 0.25F && PovEffectMath.portalAlpha(1F) == 1F,
            "Portal fade endpoints are not native");
        require(PovEffectMath.nauseaStretch(0F) == 1F && PovEffectMath.fogDistance(128F, 1F, true) == 5F
            && PovEffectMath.fogDistance(128F, 1F, false) == 15F, "Nausea/fog endpoints are not native");
        require(PovEffectMath.darkness(0F, 1F) == 0.45F && PovEffectMath.darkness(40F, 1F) == 0F
            && PovEffectMath.totem(12F, -0.5F, 0.5F, 320, 180).equals(PovEffectMath.totem(12F, -0.5F, 0.5F, 320, 180)),
            "Effect math must be deterministic for frozen/repeated seeks");
        System.out.println("PASS: native screen-effect activation, typed persistence, independent copies, split/shift and deterministic math");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
