package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.camera.clips.hud.HotbarContent;
import mchorse.bbs_mod.camera.clips.hud.HotbarLayout;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** Native HUD overrides and POV presentation. Empty tracks preserve runtime fallbacks. */
public final class PovHudTracks extends PovTrackGroup
{
    public final HotbarContent content = new HotbarContent("content", KeyframeFactories.ITEM_SNAPSHOT);
    public final HotbarLayout surface = new HotbarLayout("surface");
    public final HudLayout crosshairSurface = new HudLayout("crosshair_surface", 16, 16);
    public final HudLayout inventorySurface = new HudLayout("inventory_surface", 176, 90);
    public final HudLayout cursorSurface = new HudLayout("cursor_surface", 32, 32);
    public final ValueStringKeys disabledTracks = new ValueStringKeys("disabled_tracks");
    public final KeyframeChannel<Boolean> visible = this.channel("visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> statusBarsVisible = this.channel("status_bars_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> crosshair = this.channel("crosshair", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> heartFlash = this.channel("heart_flash", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> absorptionFlash = this.channel("absorption_flash", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> inventoryVisible = this.channel("inventory_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> cursorVisible = this.channel("cursor_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<String> cursorItem = this.channel("cursor_item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<Double> cursorX = this.channel("cursor_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> cursorY = this.channel("cursor_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Link> cursorTexture = this.channel("cursor_texture", KeyframeFactories.LINK);
    public final KeyframeChannel<Vector4f> cursorCrop = this.channel("cursor_crop", KeyframeFactories.CURSOR_CROP);
    public final KeyframeChannel<Float> cursorScale = this.channel("cursor_scale", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Transform> layout = this.channel("layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> slotsLayout = this.channel("slots_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> heartsLayout = this.channel("hearts_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> foodLayout = this.channel("food_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> experienceLayout = this.channel("experience_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> cursorLayout = this.channel("cursor_layout", KeyframeFactories.TRANSFORM);
    public final List<KeyframeChannel<String>> inventory;

    public PovHudTracks(String id)
    {
        super(id);

        this.add(this.content);
        this.surface.useKeyframes.set(true);
        this.crosshairSurface.useKeyframes.set(true);
        this.add(this.surface);
        this.crosshairSurface.uniform.anchorY.set(0.5D);
        this.crosshairSurface.uniform.windowY.set(0.5D);
        this.crosshairSurface.uniform.y.set(0D);
        this.add(this.crosshairSurface);
        this.inventorySurface.useKeyframes.set(true);
        this.inventorySurface.uniform.anchorY.set(0.5D);
        this.inventorySurface.uniform.windowY.set(0.5D);
        this.inventorySurface.uniform.y.set(0D);
        this.add(this.inventorySurface);
        this.cursorSurface.useKeyframes.set(true);
        this.cursorSurface.uniform.anchorX.set(0D);
        this.cursorSurface.uniform.anchorY.set(0D);
        this.cursorSurface.uniform.windowY.set(0.5D);
        this.cursorSurface.uniform.y.set(0D);
        this.add(this.cursorSurface);
        this.add(this.disabledTracks);

        ValueGroup inventory = new ValueGroup("inventory");
        List<KeyframeChannel<String>> slots = new ArrayList<>();

        for (int i = 0; i < 27; i++)
        {
            KeyframeChannel<String> slot = new KeyframeChannel<>("slot_" + i, KeyframeFactories.ITEM_SNAPSHOT);

            slots.add(slot);
            inventory.add(slot);
        }

        this.inventory = List.copyOf(slots);
        this.add(inventory);
    }

}
