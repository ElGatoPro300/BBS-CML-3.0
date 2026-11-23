import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.pov.PovParticleRuntime;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Hand;

import java.util.List;

/** Consumption bursts remain distinct and visibility is evaluated at emission time during seeks. */
public final class PovWorldClientCheckItemParticles
{
    public static void verify()
    {
        capture();
        Replay replay = new Replay("item-particle-visibility");
        PovParticleClip clip = new PovParticleClip();
        clip.itemUse.set(true);
        clip.collision.set(false);
        clip.settings.insert(0F, PovClientParticles.capture(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.APPLE))));
        clip.lifetime.insert(0F, 20);
        clip.count.insert(0F, 1);
        replay.pov.hand.showUseParticles.insert(0F, true);
        replay.pov.hand.showUseParticles.insert(2F, false);
        PovParticleRuntime runtime = new PovParticleRuntime();
        try
        {
            PovWorldClientCheck.require(runtime.sample(clip, replay, null, 4F).size() == 2,
                "Turning off item-use emissions erased surviving older particles or emitted new particles");
            PovWorldClientCheck.require(runtime.sample(clip, replay, null, 1F).size() == 2,
                "Reverse seek did not reconstruct item-use visibility at each birth tick");
            runtime.sample(clip, replay, null, 4F);
            replay.pov.hand.showUseParticles.insert(0F, false);
            PovWorldClientCheck.require(runtime.sample(clip, replay, null, 4F).isEmpty(), "Paused visibility edits left stale consumption particles");
            clip.itemUse.set(false);
            PovWorldClientCheck.require(runtime.sample(clip, replay, null, 4F).size() == 5,
                "Hand item-use visibility filtered unrelated particle emissions");
            clip.itemUse.set(true);
            clip.frequency.insert(0F, 3);
            replay.pov.hand.showUseParticles.insert(2F, true);
            PovWorldClientCheck.require(runtime.sample(clip, replay, null, 4F).size() == 1,
                "Filtering particle births changed the emission frequency phase");
        }
        finally
        {
            runtime.clear();
        }
        System.out.println("PASS: native item-use particle capture/classification, surviving older particles, emission-time switches, reverse seeks and paused edits");
    }

    private static void capture()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntityAccessor player = (ClientPlayerEntityAccessor) client.player;
        LivingEntityItemAccessor living = (LivingEntityItemAccessor) client.player;
        boolean using = player.bbs$isPovUsingItem();
        Hand hand = player.bbs$getPovActiveHand();
        ItemStack active = client.player.getActiveItem();
        int remaining = client.player.getItemUseTimeLeft();
        ItemStack apple = new ItemStack(Items.APPLE);
        Replay replay = new Replay("capture-consumption");
        replay.pov.enabled.set(true);
        try (VanillaParticleScope scope = VanillaParticleScope.isolated())
        {
            player.bbs$setPovUsingItem(true);
            player.bbs$setPovActiveHand(Hand.MAIN_HAND);
            living.setActiveItemStack(apple);
            living.setItemUseTimeLeft(20);
            PovCapture capture = new PovCapture(replay);
            for (ItemStack item : List.of(apple, new ItemStack(Items.DIAMOND)))
            {
                ItemStackParticleEffect effect = new ItemStackParticleEffect(ParticleTypes.ITEM, item);
                Particle particle = ((VanillaParticleFactory) client.particleManager).bbs$createParticle(effect,
                    client.player.getX(), client.player.getY(), client.player.getZ(), 0D, 0D, 0D);
                capture.queueParticle(effect, particle, client.player.getX(), client.player.getY(), client.player.getZ(), 0D, 0D, 0D);
                particle.markDead();
            }
            capture.capture(10);
            capture.merge(replay);
            List<PovParticleClip> clips = replay.pov.actions.getClips(PovParticleClip.class);
            PovWorldClientCheck.require(clips.size() == 2 && clips.stream().filter(clip -> clip.itemUse.get()).count() == 1
                && replay.pov.hand.showUseParticles.interpolate(10F, false), "Consumption capture mixed unrelated item particles or omitted its hand visibility sample");
            Replay copy = new Replay("consumption-copy");
            copy.fromData(replay.toData());
            PovWorldClientCheck.require(copy.pov.actions.getClips(PovParticleClip.class).stream().filter(clip -> clip.itemUse.get()).count() == 1,
                "Native particle persistence lost the consumption-emission tag");
        }
        finally
        {
            player.bbs$setPovUsingItem(using);
            player.bbs$setPovActiveHand(hand);
            living.setActiveItemStack(active);
            living.setItemUseTimeLeft(remaining);
        }
    }
}
