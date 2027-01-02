package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.PovPlaybackInput;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.input.GamepadMotion;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin
{
    private static float getMovementMultiplier(boolean positive, boolean negative)
    {
        return positive == negative ? 0F : (positive ? 1F : -1F);
    }

    /** The stick goes as is, so the actor can walk slower than with the keys. */
    private void applyGamepad(KeyboardInput input, GamepadMotion motion)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        input.forwardImpulse = motion.getForward();
        input.leftImpulse = motion.getLeft();
        input.up = motion.getForward() > 0F;
        input.down = motion.getForward() < 0F;
        input.left = motion.getLeft() > 0F;
        input.right = motion.getLeft() < 0F;

        if (player != null && motion.isSprinting() && input.forwardImpulse >= 0.8F && !input.shiftKeyDown)
        {
            player.setSprinting(true);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    public void onTick(boolean slowDown, float slowDownFactor, CallbackInfo info)
    {
        KeyboardInput input = (KeyboardInput) (Object) this;
        if (PovPlaybackInput.isLocked())
        {
            input.forwardImpulse = 0F;
            input.leftImpulse = 0F;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
            return;
        }
        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (
            menu instanceof UIDashboard dashboard &&
            dashboard.getPanels().panel instanceof UIFilmPanel filmPanel &&
            filmPanel.getController().isControlling() &&
            ClientNetwork.isIsBBSModOnServer()
        ) {
            input.up = Window.isKeyPressed(InputCodes.KEY_W);
            input.down = Window.isKeyPressed(InputCodes.KEY_S);
            input.left = Window.isKeyPressed(InputCodes.KEY_A);
            input.right = Window.isKeyPressed(InputCodes.KEY_D);
            input.forwardImpulse = getMovementMultiplier(input.up, input.down);
            input.leftImpulse = getMovementMultiplier(input.left, input.right);
            input.jumping = Window.isKeyPressed(InputCodes.KEY_SPACE);
            input.shiftKeyDown = Window.isKeyPressed(InputCodes.KEY_LEFT_SHIFT);

            GamepadMotion motion = BBSModClient.getGamepad().getMotion();

            if (motion.isMoving())
            {
                this.applyGamepad(input, motion);
            }

            if (slowDown)
            {
                input.leftImpulse *= slowDownFactor;
                input.forwardImpulse *= slowDownFactor;
            }
        }
    }
}
