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
import net.minecraft.world.entity.player.Input;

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
        input.keyPresses = new Input(
            motion.getForward() > 0F,
            motion.getForward() < 0F,
            motion.getLeft() > 0F,
            motion.getLeft() < 0F,
            input.keyPresses.jump(),
            input.keyPresses.shift(),
            input.keyPresses.sprint()
        );

        if (player != null && motion.isSprinting() && input.forwardImpulse >= 0.8F && !input.keyPresses.shift())
        {
            player.setSprinting(true);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    public void onTick(CallbackInfo info)
    {
        KeyboardInput input = (KeyboardInput) (Object) this;
        if (PovPlaybackInput.isLocked())
        {
            input.forwardImpulse = 0F;
            input.leftImpulse = 0F;
            input.keyPresses = Input.EMPTY;
            return;
        }
        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (
            menu instanceof UIDashboard dashboard &&
            dashboard.getPanels().panel instanceof UIFilmPanel filmPanel &&
            filmPanel.getController().isControlling() &&
            ClientNetwork.isIsBBSModOnServer()
        ) {
            boolean forward = Window.isKeyPressed(InputCodes.KEY_W);
            boolean backward = Window.isKeyPressed(InputCodes.KEY_S);
            boolean left = Window.isKeyPressed(InputCodes.KEY_A);
            boolean right = Window.isKeyPressed(InputCodes.KEY_D);
            boolean jump = Window.isKeyPressed(InputCodes.KEY_SPACE);
            boolean sneak = Window.isKeyPressed(InputCodes.KEY_LEFT_SHIFT);
            boolean sprint = false;

            input.keyPresses = new Input(forward, backward, left, right, jump, sneak, sprint);
            input.forwardImpulse = getMovementMultiplier(forward, backward);
            input.leftImpulse = getMovementMultiplier(left, right);

            GamepadMotion motion = BBSModClient.getGamepad().getMotion();

            if (motion.isMoving())
            {
                this.applyGamepad(input, motion);
            }
        }
    }
}
