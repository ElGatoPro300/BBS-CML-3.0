package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.entities.MCEntity;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.block.BlockState;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * TEMPORARY. Writes what the capture of a minecart reads and what the game draws it with, to {@code logs/bbs_cart_debug.log} in the game
 * folder, to find where its turn goes wrong: each tick of the take (REC), the rolling sound of each tick (SND), each tick the form of
 * a cart is synced with the replay (SYNC) and each frame it is drawn in (FRAME). Remove it, and its calls, when the fault is found.
 */
public final class CartDebugLog
{
    /** Set to false to stop the log without removing the calls. */
    public static final boolean ENABLED = true;
    /** The most lines of a run, so a long play cannot fill the disk. */
    private static final int MAX_LINES = 200_000;
    private static final long START = System.nanoTime();

    private static BufferedWriter writer;
    private static int lines;

    private CartDebugLog()
    {}

    private static synchronized void write(String line)
    {
        if (!ENABLED || lines >= MAX_LINES)
        {
            return;
        }

        try
        {
            if (writer == null)
            {
                Path file = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("bbs_cart_debug.log");

                Files.createDirectories(file.getParent());
                writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
                writer.write("# TEMPORARY log of the capture and the drawing of minecarts; ms since the game started\n");
            }

            writer.write(String.format(Locale.ROOT, "%d ", (System.nanoTime() - START) / 1_000_000L) + line + "\n");
            lines += 1;

            if (lines % 50 == 0)
            {
                writer.flush();
            }
        }
        catch (IOException exception)
        {
            /* A log that cannot be written is left alone */
        }
    }

    private static String point(Vec3d p)
    {
        return p == null ? "null" : String.format(Locale.ROOT, "(%.3f,%.3f,%.3f)", p.x, p.y, p.z);
    }

    private static String angles(float[] angles)
    {
        return angles == null ? "none" : String.format(Locale.ROOT, "yaw=%.2f pitch=%.2f", angles[0], angles[1]);
    }

    /** A tick of the take: the cart as the entity holds it and as the capture wrote it. */
    static void recorded(int tick, AbstractMinecartEntity cart, MCEntity wrapper)
    {
        if (!ENABLED)
        {
            return;
        }

        write(String.format(Locale.ROOT, "REC tick=%d id=%d pos=%s tracked=%s vel=%s entityYaw=%.2f entityPitch=%.2f wroteYaw=%.2f wrotePitch=%.2f wrotePos=(%.3f,%.3f,%.3f) rail=%s onRail=%s",
            tick, cart.getId(), point(cart.getPos()), point(cart.getTrackedPosition().getPos()), point(cart.getVelocity()), cart.getYaw(), cart.getPitch(),
            wrapper.getYaw(), wrapper.getPitch(), wrapper.getX(), wrapper.getY(), wrapper.getZ(), wrapper instanceof RailVehicleEntity, cart.isOnRail()));
    }

    /** The rolling sound of a cart at a tick: the volume of the game's loop (negative when none was found), the velocity and what the plan decided. */
    static void sound(int tick, AbstractMinecartEntity cart, float real, double speed, float volume)
    {
        if (ENABLED)
        {
            write(String.format(Locale.ROOT, "SND tick=%d id=%d realVolume=%.3f speed=%.3f onRail=%s start=%.3f", tick, cart.getId(), real, speed, cart.isOnRail(), volume));
        }
    }

    /** A tick of the form of a cart: what the replay says and where the stand-in is. */
    public static void synced(AbstractMinecartEntity stand, double x, double y, double z, float yaw, float headYaw, float bodyYaw, float pitch)
    {
        if (!ENABLED)
        {
            return;
        }

        write(String.format(Locale.ROOT, "SYNC stand=%s replayPos=(%.3f,%.3f,%.3f) replayYaw=%.2f head=%.2f body=%.2f pitch=%.2f standYaw=%.2f standPitch=%.2f",
            point(stand.getPos()), x, y, z, yaw, headYaw, bodyYaw, pitch, stand.getYaw(), stand.getPitch()));
    }

    /** A frame the game draws a cart in: what its renderer will work the turn out from, as it does. */
    public static void frame(AbstractMinecartEntity cart, float tickDelta)
    {
        if (!ENABLED)
        {
            return;
        }

        double x = MathHelper.lerp(tickDelta, cart.lastRenderX, cart.getX());
        double y = MathHelper.lerp(tickDelta, cart.lastRenderY, cart.getY());
        double z = MathHelper.lerp(tickDelta, cart.lastRenderZ, cart.getZ());
        Vec3d snapped = cart.snapPositionToRail(x, y, z);
        Vec3d ahead = cart.snapPositionToRailWithOffset(x, y, z, 0.30000001192092896D);
        Vec3d behind = cart.snapPositionToRailWithOffset(x, y, z, -0.30000001192092896D);
        BlockPos block = BlockPos.ofFloored(x, y, z);
        BlockState state = cart.getWorld().getBlockState(block);
        BlockState below = cart.getWorld().getBlockState(block.down());

        write(String.format(Locale.ROOT, "FRAME delta=%.3f drawAt=(%.3f,%.3f,%.3f) snapped=%s ahead=%s behind=%s vanilla=%s block=%s below=%s standYaw=%.2f standPitch=%.2f",
            tickDelta, x, y, z, point(snapped), point(ahead), point(behind),
            angles(RailAngles.of(snapped == null ? null : new double[] {snapped.x, snapped.y, snapped.z}, ahead == null ? null : new double[] {ahead.x, ahead.y, ahead.z},
                behind == null ? null : new double[] {behind.x, behind.y, behind.z})), state.getBlock().getTranslationKey(), below.getBlock().getTranslationKey(), cart.getYaw(), cart.getPitch()));
    }
}
