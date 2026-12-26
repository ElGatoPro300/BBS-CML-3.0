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

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.glfw.GLFW;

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
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        input.movementForward = motion.getForward();
        input.movementSideways = motion.getLeft();
        input.pressingForward = motion.getForward() > 0F;
        input.pressingBack = motion.getForward() < 0F;
        input.pressingLeft = motion.getLeft() > 0F;
        input.pressingRight = motion.getLeft() < 0F;

        if (player != null && motion.isSprinting() && input.movementForward >= 0.8F && !input.sneaking)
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
            input.movementForward = 0F;
            input.movementSideways = 0F;
            input.pressingForward = false;
            input.pressingBack = false;
            input.pressingLeft = false;
            input.pressingRight = false;
            input.jumping = false;
            input.sneaking = false;
            return;
        }
        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (
            menu instanceof UIDashboard dashboard &&
            dashboard.getPanels().panel instanceof UIFilmPanel filmPanel &&
            filmPanel.getController().isControlling() &&
            ClientNetwork.isIsBBSModOnServer()
        ) {
            input.pressingForward = Window.isKeyPressed(GLFW.GLFW_KEY_W);
            input.pressingBack = Window.isKeyPressed(GLFW.GLFW_KEY_S);
            input.pressingLeft = Window.isKeyPressed(GLFW.GLFW_KEY_A);
            input.pressingRight = Window.isKeyPressed(GLFW.GLFW_KEY_D);
            input.movementForward = getMovementMultiplier(input.pressingForward, input.pressingBack);
            input.movementSideways = getMovementMultiplier(input.pressingLeft, input.pressingRight);
            input.jumping = Window.isKeyPressed(GLFW.GLFW_KEY_SPACE);
            input.sneaking = Window.isKeyPressed(GLFW.GLFW_KEY_LEFT_SHIFT);

            GamepadMotion motion = BBSModClient.getGamepad().getMotion();

            if (motion.isMoving())
            {
                this.applyGamepad(input, motion);
            }

            if (slowDown)
            {
                input.movementSideways *= slowDownFactor;
                input.movementForward *= slowDownFactor;
            }
        }
    }
}
