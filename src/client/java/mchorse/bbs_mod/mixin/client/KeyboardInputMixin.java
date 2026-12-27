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
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.glfw.GLFW;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin extends Input
{
    private static float getMovementMultiplier(boolean positive, boolean negative)
    {
        return positive == negative ? 0F : (positive ? 1F : -1F);
    }

    /** The stick goes as is, so the actor can walk slower than with the keys. */
    private void applyGamepad(GamepadMotion motion)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        this.movementVector = new Vec2f(motion.getLeft(), motion.getForward());
        this.playerInput = new PlayerInput(
            motion.getForward() > 0F,
            motion.getForward() < 0F,
            motion.getLeft() > 0F,
            motion.getLeft() < 0F,
            this.playerInput.jump(),
            this.playerInput.sneak(),
            this.playerInput.sprint()
        );

        if (player != null && motion.isSprinting() && motion.getForward() >= 0.8F && !this.playerInput.sneak())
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
            this.movementVector = Vec2f.ZERO;
            this.playerInput = PlayerInput.DEFAULT;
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
            boolean forward = Window.isKeyPressed(GLFW.GLFW_KEY_W);
            boolean backward = Window.isKeyPressed(GLFW.GLFW_KEY_S);
            boolean left = Window.isKeyPressed(GLFW.GLFW_KEY_A);
            boolean right = Window.isKeyPressed(GLFW.GLFW_KEY_D);
            boolean jump = Window.isKeyPressed(GLFW.GLFW_KEY_SPACE);
            boolean sneak = Window.isKeyPressed(GLFW.GLFW_KEY_LEFT_SHIFT);
            boolean sprint = false;

            this.playerInput = new PlayerInput(forward, backward, left, right, jump, sneak, sprint);
            /* Minecraft derives locomotion separately from the button snapshot. */
            this.movementVector = new Vec2f(getMovementMultiplier(left, right), getMovementMultiplier(forward, backward)).normalize();

            GamepadMotion motion = BBSModClient.getGamepad().getMotion();

            if (motion.isMoving())
            {
                this.applyGamepad(motion);
            }
        }
    }
}
