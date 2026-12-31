package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.Predicate;

/** The hands of the player who looks through their own eyes, when their form animates them itself. */
public final class MorphFirstPerson
{
    private MorphFirstPerson()
    {}

    /** @return whether the form took care of the hands; the game draws its own otherwise */
    public static boolean render(LocalPlayer player, PoseStack matrices, int light, float tickDelta)
    {
        Morph morph = Morph.getMorph(player);

        if (morph == null || !supports(morph.getForm(), player, player.getMainHandItem(), player.getOffhandItem()))
        {
            return false;
        }

        boolean arms = !player.isInvisible();

        return render(morph.getForm(), morph.entity, player, matrices, light, tickDelta, (bone) -> arms,
            Minecraft.getInstance().options.bobView().get(), null);
    }

    /** A map is read on the hands of the game, and the poses for the eyes are made for a right-handed player. */
    public static boolean supports(Form form, LocalPlayer player, ItemStack main, ItemStack off)
    {
        return form instanceof ModelForm && player.getMainArm() == HumanoidArm.RIGHT
            && !main.is(Items.FILLED_MAP) && !off.is(Items.FILLED_MAP)
            && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer && renderer.animatesFirstPerson();
    }

    /**
     * Draws the hands of a form that {@link #supports} them.
     *
     * @param arms the arm bones that are shown
     * @param bobbing whether the stack already moves with the steps
     * @param bones where the drawn bones are kept, or {@code null}
     */
    public static boolean render(Form form, IEntity entity, LocalPlayer player, PoseStack matrices, int light, float tickDelta,
        Predicate<String> arms, boolean bobbing, MatrixCache bones)
    {
        /* Shaders draw the hands twice, and the spyglass hides them */
        if (player.isScoping() || BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(ItemStack.EMPTY))
        {
            return true;
        }

        return ((ModelFormRenderer) FormUtilsClient.getRenderer(form)).renderFirstPerson(new FormRenderingContext()
            .set(FormRenderType.ITEM_FP, entity, matrices, light, OverlayTexture.NO_OVERLAY, tickDelta), arms, bobbing, bones);
    }
}
