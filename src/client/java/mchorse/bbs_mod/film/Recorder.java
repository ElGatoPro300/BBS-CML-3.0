package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HotbarRecording;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.ProjectileCapture;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Inventory;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

public class Recorder extends WorldFilmController
{
    public ReplayKeyframes keyframes = new ReplayKeyframes("keyframes");
    public FormProperties properties = new FormProperties("properties");
    public Inventory inventory = new Inventory("inventory");
    public float hp;
    public float hunger;
    public int xpLevel;
    public float xpProgress;

    private static Matrix4f perspective = new Matrix4f();

    public Form lastForm;
    public Vector3d lastPosition;
    public Vector4f lastRotation;

    public int countdown;
    private final MobCaptureRecorder mobCapture = new MobCaptureRecorder();
    private final ProjectileCapture projectileCapture = new ProjectileCapture();
    public final int initialTick;
    public final PovCapture pov;
    private final Replay targetReplay;
    private final Runnable returnToEditor;

    public static void renderCameraPreview(Position position, Camera camera, MatrixStack stack)
    {
        renderCameraPreview(position, camera, stack, 1F, 1F, 1F, 1F, true);
    }

    /** The frustum of a camera in a color; the line that goes straight ahead is only drawn for the current camera. */
    public static void renderCameraPreview(Position position, Camera camera, MatrixStack stack, float r, float g, float b, float a, boolean drawForward)
    {
        if (!BBSSettings.recordingOverlays.get())
        {
            return;
        }

        Vector4f vector = Vectors.TEMP_4F;
        Matrix4f matrix = Matrices.TEMP_4F;
        float x = (float) (position.point.x - camera.getPos().x);
        float y = (float) (position.point.y - camera.getPos().y);
        float z = (float) (position.point.z - camera.getPos().z);
        float fov = MathUtils.toRad(position.angle.fov);
        float aspect = BBSRendering.getVideoWidth() / (float) BBSRendering.getVideoHeight();
        float thickness = 0.025F;

        perspective.identity().perspective(fov, aspect, 0.001F, 100F).invert();

        matrix.identity()
            .rotateY(MathUtils.toRad(position.angle.yaw + 180))
            .rotateX(MathUtils.toRad(-position.angle.pitch))
            .rotateZ(MathUtils.toRad(-position.angle.roll));

        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        appendCameraBodyAndFrame(builder, stack, position, x, y, z, fov, aspect, r, g, b, a, drawForward);

        transformFrustum(vector, matrix, 1F, 1F);
        Draw.fillBoxTo(builder, stack, x, y, z, x + vector.x, y + vector.y, z + vector.z, thickness, r, g, b, a);

        transformFrustum(vector, matrix, -1F, 1F);
        Draw.fillBoxTo(builder, stack, x, y, z, x + vector.x, y + vector.y, z + vector.z, thickness, r, g, b, a);

        transformFrustum(vector, matrix, 1F, -1F);
        Draw.fillBoxTo(builder, stack, x, y, z, x + vector.x, y + vector.y, z + vector.z, thickness, r, g, b, a);

        transformFrustum(vector, matrix, -1F, -1F);
        Draw.fillBoxTo(builder, stack, x, y, z, x + vector.x, y + vector.y, z + vector.z, thickness, r, g, b, a);

        if (drawForward)
        {
            transformFrustum(vector, matrix, 0F, 0F);
            Draw.fillBoxTo(builder, stack, x, y, z, x + vector.x, y + vector.y, z + vector.z, thickness, 0F, 0.5F, 1F, 1F);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());

        RenderSystem.disableDepthTest();
    }

    /** Draws the camera body, lens and near framing rectangle aligned with the infinite frustum rays. */
    private static void appendCameraBodyAndFrame(
        BufferBuilder builder,
        MatrixStack stack,
        Position position,
        float x,
        float y,
        float z,
        float fovRad,
        float aspect,
        float r,
        float g,
        float b,
        float a,
        boolean drawForward)
    {
        float distance = 1.2F;
        float h = (float) Math.tan(fovRad / 2D) * distance;
        float w = h * aspect;
        float halfT = 0.0075F;
        float frameZ = -distance;

        Matrix4f cameraRotation = new Matrix4f()
            .rotateY(MathUtils.toRad(-position.angle.yaw))
            .rotateX(MathUtils.toRad(-position.angle.pitch))
            .rotateZ(MathUtils.toRad(position.angle.roll));

        stack.push();
        stack.translate(x, y, z);
        stack.multiplyPositionMatrix(cameraRotation);

        /* Camera body (shaded) + lens in the forward blue tint when active, or camera tint otherwise */
        float bodyR = drawForward ? 0F : r * 0.72F;
        float bodyG = drawForward ? 0.32F : g * 0.72F;
        float bodyB = drawForward ? 0.72F : b * 0.72F;
        float lensR = drawForward ? 0F : r;
        float lensG = drawForward ? 0.5F : g;
        float lensB = drawForward ? 1F : b;

        Draw.fillBox(builder, stack, -0.16F, -0.1F, -0.12F, 0.16F, 0.1F, 0.14F, bodyR, bodyG, bodyB, a);
        Draw.fillBox(builder, stack, -0.08F, -0.06F, -0.22F, 0.08F, 0.06F, -0.12F, lensR, lensG, lensB, a);

        /* Near framing rectangle matching the camera FOV, aspect ratio and infinite frustum rays */
        Draw.fillBox(builder, stack, -w, -h - halfT, frameZ - halfT, w, -h + halfT, frameZ + halfT, r, g, b, a);
        Draw.fillBox(builder, stack, -w, h - halfT, frameZ - halfT, w, h + halfT, frameZ + halfT, r, g, b, a);
        Draw.fillBox(builder, stack, -w - halfT, -h - halfT, frameZ - halfT, -w + halfT, h + halfT, frameZ + halfT, r, g, b, a);
        Draw.fillBox(builder, stack, w - halfT, -h - halfT, frameZ - halfT, w + halfT, h + halfT, frameZ + halfT, r, g, b, a);

        stack.pop();
    }

    private static void transformFrustum(Vector4f vector, Matrix4f matrix, float x, float y)
    {
        vector.set(x, y, 0F, 1F);
        vector.mul(perspective);
        vector.w = 1F;
        vector.normalize().mul(100F);
        vector.w = 1F;
        vector.mul(matrix);
    }

    public Recorder(Film film, Form form, int replayId, int tick)
    {
        this(film, form, replayId, tick, null);
    }

    public Recorder(Film film, Form form, int replayId, int tick, Runnable returnToEditor)
    {
        super(film);

        this.lastForm = FormUtils.copy(form);
        this.returnToEditor = returnToEditor;
        this.exception = replayId;
        this.tick = tick;
        this.countdown = TimeUtils.toTick(BBSSettings.recordingCountdown.get());
        this.initialTick = tick;
        this.targetReplay = CollectionUtils.getSafe(film.replays.getList(), replayId);
        this.pov = new PovCapture(this.targetReplay, this.isPovClipTake());
    }

    public boolean isPovClipTake()
    {
        return this.returnToEditor != null;
    }

    public void returnToEditor()
    {
        if (this.returnToEditor != null)
        {
            this.returnToEditor.run();
        }
    }

    public Replay resolveTarget(Film film)
    {
        if (film == null)
        {
            return null;
        }

        if (!this.isPovClipTake())
        {
            return CollectionUtils.getSafe(film.replays.getList(), this.exception);
        }

        if (film != this.film || this.lastPosition == null || this.targetReplay == null)
        {
            return null;
        }

        List<Replay> replays = film.replays.getList();
        int index = CollectionUtils.getIndex(replays, this.targetReplay);

        if (index >= 0)
        {
            return this.targetReplay;
        }

        /* A collaboration snapshot can recreate the actor while the HUD is hidden. */
        String stableId = this.targetReplay.stableId.get();

        if (!stableId.isEmpty())
        {
            return replays.stream().filter(replay -> stableId.equals(replay.stableId.get())).findFirst().orElse(null);
        }

        Replay atOriginalIndex = CollectionUtils.getSafe(replays, this.exception);

        return this.targetReplay.equals(atOriginalIndex) ? atOriginalIndex : null;
    }

    public MobCaptureRecorder getMobCapture()
    {
        return this.mobCapture;
    }

    public ProjectileCapture getProjectileCapture()
    {
        return this.projectileCapture;
    }

    public boolean hasNotStarted()
    {
        return this.countdown > 0;
    }

    public void update()
    {
        if (!this.advanceCountdown())
        {
            return;
        }

        this.capturePlayerFrame();
        this.mobCapture.recordTick(this.film, this.tick);
        this.mobCapture.recordPlayerMount(this.film, this.tick, this.exception);
        this.mobCapture.recordRopes(this.film, this.tick, this.exception);
        this.mobCapture.recordParticleEffects(this.film, this.tick, this.exception);
        this.projectileCapture.recordTick(this.film, this.tick, this.mobCapture, this.getActors());
        super.update();
    }

    /** Paused native screens extend the take without simulating film/world actors or actions. */
    public void updatePausedPov()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!client.isPaused() || client.player == null || this.paused || !this.pov.capturesPausedScreen(client.currentScreen)
            || !this.advanceCountdown())
        {
            return;
        }
        this.capturePlayerFrame();
        this.tick += 1;
    }

    private boolean advanceCountdown()
    {
        if (this.hasNotStarted())
        {
            this.countdown -= 1;
            return false;
        }
        return true;
    }

    private void capturePlayerFrame()
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (this.lastPosition == null)
        {
            this.lastPosition = new Vector3d(player.getX(), player.getY(), player.getZ());
            this.lastRotation = new Vector4f(player.getYaw(), player.getPitch(), player.getHeadYaw(), player.getBodyYaw());
            this.inventory.fromPlayer(player);

            this.hp = player.getHealth();
            this.hunger = player.getHungerManager().getFoodLevel();
            this.xpLevel = player.experienceLevel;
            this.xpProgress = player.experienceProgress;
        }

        if (this.tick >= 0)
        {
            Morph morph = Morph.getMorph(player);

            this.keyframes.record(this.tick, morph.entity, null);
            this.keyframes.recordHandBobbing(this.tick, player.distanceMoved, player.strideDistance);
            HotbarRecording.recordJump(this.keyframes, this.tick, player.getMountJumpStrength());
            this.pov.capture(this.tick);
        }
    }

    public void render(WorldRenderContext context)
    {
        super.render(context);

        renderCameraPreview(this.position, context.camera(), context.matrixStack());
    }

    @Override
    public void shutdown()
    {
        Vector3d pos = this.lastPosition;

        if (pos != null)
        {
            Vector4f rot = this.lastRotation;

            PlayerUtils.teleport(pos.x, pos.y, pos.z, rot.z, rot.y);
            ClientNetwork.sendPlayerForm(this.lastForm);
        }

        super.shutdown();
    }
}
