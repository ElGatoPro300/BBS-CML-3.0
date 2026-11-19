import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.pov.PovPlaybackInput;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;

import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Real keyboard, movement and native action hooks; remapping never writes user options. */
public final class PovWorldClientCheckInput
{
    private static Field field(String name) throws Exception
    {
        Field field = MinecraftClient.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static boolean dispatch(KeyBinding binding, int action)
    {
        InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(binding);
        if (bound.getCategory() == InputUtil.Type.MOUSE)
        {
            return false;
        }
        int key = bound.getCategory() == InputUtil.Type.SCANCODE ? GLFW.GLFW_KEY_UNKNOWN : bound.getCode();
        int scan = bound.getCategory() == InputUtil.Type.SCANCODE ? bound.getCode() : 0;
        MinecraftClient client = MinecraftClient.getInstance();
        client.keyboard.onKey(client.getWindow().getHandle(), key, scan, action, 0);
        return true;
    }

    private void verifyBindings() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        KeyBinding video = BBSModClient.getKeyRecordVideo();
        KeyBinding perspective = client.options.togglePerspectiveKey;
        InputUtil.Key previousVideo = KeyBindingHelper.getBoundKeyOf(video);
        InputUtil.Key previousPerspective = KeyBindingHelper.getBoundKeyOf(perspective);
        try
        {
            video.setBoundKey(InputUtil.fromKeyCode(GLFW.GLFW_KEY_F8, 0));
            perspective.setBoundKey(InputUtil.fromKeyCode(GLFW.GLFW_KEY_F9, 0));
            KeyBinding.updateKeysByCode();
            PovWorldClientCheck.require(PovPlaybackInput.allowsKey(GLFW.GLFW_KEY_F8, 0)
                && PovPlaybackInput.allowsKey(GLFW.GLFW_KEY_F9, 0), "POV input hardcoded the original video/perspective keys");
        }
        finally
        {
            video.setBoundKey(previousVideo);
            perspective.setBoundKey(previousPerspective);
            KeyBinding.updateKeysByCode();
        }
        boolean forward = client.options.forwardKey.isPressed();
        try
        {
            client.options.forwardKey.setPressed(true);
            KeyboardInput input = (KeyboardInput) client.player.input;
            input.tick(false, 1F);
            PovWorldClientCheck.require(input.movementForward == 0F && !input.pressingForward, "Pre-held movement escaped the native POV lock");
            if (dispatch(client.options.forwardKey, GLFW.GLFW_RELEASE))
            {
                PovWorldClientCheck.require(!client.options.forwardKey.isPressed(), "Playback lock swallowed a real key release");
            }
            dispatch(client.options.inventoryKey, GLFW.GLFW_PRESS);
            PovWorldClientCheck.require(client.currentScreen == null && !client.options.inventoryKey.isPressed(),
                "Playback key dispatch opened a live inventory behind visual presentation");
            dispatch(client.options.inventoryKey, GLFW.GLFW_RELEASE);
        }
        finally
        {
            client.options.forwardKey.setPressed(forward);
        }
    }

    private void verifyActions() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        for (String name : new String[] {"doAttack", "doItemUse"})
        {
            Field cooldown = field(name.equals("doAttack") ? "attackCooldown" : "itemUseCooldown");
            int previous = cooldown.getInt(client);
            boolean swinging = client.player.handSwinging;
            HitResult hit = client.crosshairTarget;
            try
            {
                cooldown.setInt(client, 0);
                client.player.handSwinging = false;
                client.crosshairTarget = BlockHitResult.createMissed(client.player.getEyePos().add(0D, 0D, 3D), Direction.UP, client.player.getBlockPos());
                Method method = MinecraftClient.class.getDeclaredMethod(name);
                method.setAccessible(true);
                method.invoke(client);
                PovWorldClientCheck.require(cooldown.getInt(client) == 0, "Live gameplay action ran during POV playback: " + name);
                PovWorldClientCheck.require(!client.player.handSwinging, "Live attack emitted a native swing during POV playback");
            }
            finally
            {
                cooldown.setInt(client, previous);
                client.player.handSwinging = swinging;
                client.crosshairTarget = hit;
            }
        }
        client.setScreen(new GameMenuScreen(false));
        try
        {
            PovWorldClientCheck.require(!PovPlaybackInput.isLocked(), "Native UI handoff inherited the world input lock");
        }
        finally
        {
            client.setScreen(null);
        }
        Films films = BBSModClient.getFilms();
        Field recorderField = Films.class.getDeclaredField("recorder");
        recorderField.setAccessible(true);
        Object previous = recorderField.get(films);
        Film film = new Film();
        film.replays.addReplay();
        Recorder recorder = new Recorder(film, null, 0, 0);
        try
        {
            recorderField.set(films, recorder);
            PovWorldClientCheck.require(!PovPlaybackInput.isLocked(), "Outside recording inherited the playback input lock");
        }
        finally
        {
            recorderField.set(films, previous);
            recorder.shutdown();
        }
    }

    public void steps(int tick) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (tick == 66)
        {
            PovWorldClientCheck.require(PovPlaybackInput.isLocked(), "Outside POV playback did not own input");
            client.options.attackKey.setPressed(true);
            client.options.useKey.setPressed(true);
            ((ClientPlayerEntityAccessor) client.player).bbs$setPovUsingItem(true);
            ((ClientPlayerEntityAccessor) client.player).bbs$setPovActiveHand(Hand.MAIN_HAND);
            ((LivingEntityItemAccessor) client.player).setActiveItemStack(client.player.getMainHandStack());
            ((LivingEntityItemAccessor) client.player).setItemUseTimeLeft(10);
        }
        if (tick == 67)
        {
            PovWorldClientCheck.require(!client.options.attackKey.isPressed() && !client.options.useKey.isPressed()
                && !client.player.isUsingItem() && client.player.getActiveItem().isEmpty(), "Client tick did not detach pre-existing live use");
            this.verifyBindings();
            this.verifyActions();
            System.out.println("PASS: actual POV gameplay key/release dispatch, remapped controls, movement/action lock and recording/UI exemptions");
        }
        if (tick == 231)
        {
            PovWorldClientCheck.require(!PovPlaybackInput.isLocked(), "Stopping the film retained its input lock");
        }
    }
}
