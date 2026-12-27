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
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin extends ClientInput
{
    private static float getMovementMultiplier(boolean positive, boolean negative)
    {
        return positive == negative ? 0F : (positive ? 1F : -1F);
    }

    /** The stick goes as is, so the actor can walk slower than with the keys. */
    private void applyGamepad(GamepadMotion motion)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        this.moveVector = new Vec2(motion.getLeft(), motion.getForward());
        this.keyPresses = new Input(
            motion.getForward() > 0F,
            motion.getForward() < 0F,
            motion.getLeft() > 0F,
            motion.getLeft() < 0F,
            this.keyPresses.jump(),
            this.keyPresses.shift(),
            this.keyPresses.sprint()
        );

        if (player != null && motion.isSprinting() && motion.getForward() >= 0.8F && !this.keyPresses.shift())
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
            this.moveVector = Vec2.ZERO;
            this.keyPresses = Input.EMPTY;
            return;
        }
        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (
            menu instanceof UIDashboard dashboard &&
            dashboard.getPanels().panel instanceof UIFilmPanel filmPanel &&
            filmPanel.getController().isControlling() &&
            ClientNetwork.isIsBBSModOnServer()
        )
        {
            boolean forward = Window.isKeyPressed(InputCodes.KEY_W);
            boolean backward = Window.isKeyPressed(InputCodes.KEY_S);
            boolean left = Window.isKeyPressed(InputCodes.KEY_A);
            boolean right = Window.isKeyPressed(InputCodes.KEY_D);
            boolean jump = Window.isKeyPressed(InputCodes.KEY_SPACE);
            boolean sneak = Window.isKeyPressed(InputCodes.KEY_LEFT_SHIFT);
            boolean sprint = false;

            this.keyPresses = new Input(forward, backward, left, right, jump, sneak, sprint);
            /* Minecraft derives locomotion separately from the button snapshot. */
            this.moveVector = new Vec2(getMovementMultiplier(left, right), getMovementMultiplier(forward, backward)).normalized();

            GamepadMotion motion = BBSModClient.getGamepad().getMotion();

            if (motion.isMoving())
            {
                this.applyGamepad(motion);
            }
        }
    }
}
