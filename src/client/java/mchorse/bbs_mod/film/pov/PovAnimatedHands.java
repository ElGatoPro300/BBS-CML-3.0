package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.renderer.MorphFirstPerson;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

import java.util.function.Predicate;

/** The hands of a replay whose model animates them itself, in place of the arms of the game. */
final class PovAnimatedHands
{
    /** Hands posed by the user, or being posed, stay on the arms of the game: those poses were made over them. */
    static boolean handles(PovPlaybackFrame frame, ClientPlayerEntity player, ItemStack main, ItemStack off)
    {
        PovHandTracks tracks = frame.replay().pov.hand;

        if (frame.entity() == null || !tracks.rightPose.isEmpty() || !tracks.leftPose.isEmpty() || !tracks.itemPose.isEmpty()
            || !tracks.pose.isEmpty() || !tracks.poseTracks.getAll().isEmpty())
        {
            return false;
        }

        if (Films.getActiveEditor() instanceof FilmEditorController editor && editor.controller.handEditor.active())
        {
            return false;
        }

        return MorphFirstPerson.supports(PovArmRenderer.form(frame), player, main, off);
    }

    static void render(PovPlaybackFrame frame, PovAnchorPlayback.Capture capture, ClientPlayerEntity player,
        MatrixStack matrices, int light, ItemStack main, ItemStack off)
    {
        Form form = PovArmRenderer.form(frame);
        IEntity entity = frame.entity();
        ItemStack previousMain = entity.getEquipmentStack(EquipmentSlot.MAINHAND);
        ItemStack previousOff = entity.getEquipmentStack(EquipmentSlot.OFFHAND);
        boolean right = PovArmRenderer.visible(frame, true);
        boolean left = PovArmRenderer.visible(frame, false);
        Predicate<String> arms = (bone) -> bone.startsWith("left") ? left : right;
        MatrixCache bones = new MatrixCache();

        try (PovArmFormScope scope = new PovArmFormScope())
        {
            scope.apply(form, frame.replay().pov.hand, frame.tick());
            entity.setEquipmentStack(EquipmentSlot.MAINHAND, main);
            entity.setEquipmentStack(EquipmentSlot.OFFHAND, off);

            if (MorphFirstPerson.render(form, entity, player, matrices, light, frame.tick() - (float) Math.floor(frame.tick()), arms, true, bones))
            {
                capture.animated(bones);
            }
        }
        finally
        {
            entity.setEquipmentStack(EquipmentSlot.MAINHAND, previousMain);
            entity.setEquipmentStack(EquipmentSlot.OFFHAND, previousOff);
        }
    }

    private PovAnimatedHands()
    {}
}
