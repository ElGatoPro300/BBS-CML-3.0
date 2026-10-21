import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Unsaved client regression for selective Pose-to-Limbs conversion and neutral return frames. */
public final class PoseToLimbsCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void check(String layer)
    {
        ModelForm form = new ModelForm();
        form.model.set("pose-to-limbs-check");
        Replay replay = new Replay("check");
        replay.form.set(form);
        KeyframeChannel<Pose> source = new KeyframeChannel<>(layer, KeyframeFactories.POSE);
        UIKeyframeSheet sheet = new UIKeyframeSheet(layer, IKey.EMPTY, 0, false, source, null);
        Pose moved = new Pose();
        moved.get("arm").translate.x = 3F;
        moved.get("default_only");
        moved.get("unknown").translate.y = 1F;
        Pose neutral = new Pose();
        Pose changed = new Pose();
        changed.get("color").color.a = 0.5F;
        changed.get("hidden").visible = false;
        changed.get("fix").fix = 1F;
        changed.get("lighting").lighting = 1F;
        Pose unselected = new Pose();
        unselected.get("outside_selection").translate.z = 2F;
        source.insert(0F, moved);
        source.insert(10F, neutral);
        source.insert(20F, changed);
        source.insert(30F, unselected);
        sheet.selection.addAll(List.of(0, 1, 2));
        source.get(0).setDuration(4F);
        source.get(0).setShape(KeyframeShape.DIAMOND);
        source.get(0).lx_m = new ArrayList<>(List.of(2F, 3F));
        Set<String> originalBones = Set.copyOf(moved.transforms.keySet());
        KeyframeChannel<PoseTransform> existing = replay.properties.registerChannel(
            PerLimbService.toPoseBoneKey("", layer, "untouched"), KeyframeFactories.POSE_TRANSFORM);
        PoseTransform untouched = new PoseTransform();
        untouched.rotate.x = 0.5F;
        existing.insert(7F, untouched);

        UIReplaysEditorUtils.posesToLimbTracks(replay, sheet, form);

        require(replay.properties.properties.size() == 6, "Conversion created channels for untouched bones");
        for (String bone : List.of("arm", "color", "hidden", "fix", "lighting"))
        {
            KeyframeChannel<PoseTransform> channel = (KeyframeChannel<PoseTransform>) replay.properties.get(
                PerLimbService.toPoseBoneKey("", layer, bone));
            require(channel != null && channel.getKeyframes().size() == 3, "Missing selected pose frames for " + bone);
            require(channel.get(1).getTick() == 10F && channel.get(1).getValue().isDefault(), "Neutral frame was lost");
            require(channel.get(0).getDuration() == 4F && channel.get(0).getShape() == KeyframeShape.DIAMOND,
                "Keyframe metadata was lost");
            require(channel.get(0).lx_m.equals(source.get(0).lx_m) && channel.get(0).lx_m != source.get(0).lx_m,
                "Bezier handles were not independently copied");
            require(channel.get(1).getValue() != channel.get(0).getValue(), "Converted values share mutable state");
        }
        require(existing.getKeyframes().size() == 1 && existing.get(0).getValue().rotate.x == 0.5F,
            "Existing untouched track was changed");
        require(moved.transforms.keySet().equals(originalBones) && neutral.transforms.isEmpty()
            && changed.transforms.size() == 4, "Conversion mutated the source poses");
        KeyframeChannel<PoseTransform> arm = (KeyframeChannel<PoseTransform>) replay.properties.get(
            PerLimbService.toPoseBoneKey("", layer, "arm"));
        require(arm.get(0).getValue().translate.x == 3F && arm.get(2).getValue().isDefault(), "Arm did not return to neutral");
        require(arm.get(0).getValue() != moved.transforms.get("arm"), "Output aliases the source pose");

        Replay emptyReplay = new Replay("empty");
        emptyReplay.form.set(form);
        KeyframeChannel<Pose> emptySource = new KeyframeChannel<>(layer, KeyframeFactories.POSE);
        Pose defaults = new Pose();
        defaults.get("default_only");
        emptySource.insert(0F, defaults);
        UIKeyframeSheet emptySheet = new UIKeyframeSheet(layer, IKey.EMPTY, 0, false, emptySource, null);
        emptySheet.selection.add(0);
        UIReplaysEditorUtils.posesToLimbTracks(emptyReplay, emptySheet, form);
        require(emptyReplay.properties.properties.isEmpty(), "Entirely neutral selection created channels");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null)
            {
                return;
            }

            this.tested = true;

            try
            {
                Model model = new Model(null);
                for (String bone : List.of("arm", "untouched", "default_only", "color", "hidden", "fix", "lighting", "outside_selection"))
                {
                    model.topGroups.add(new ModelGroup(bone));
                }
                model.initialize();
                BBSModClient.getModels().models.put("pose-to-limbs-check",
                    new ModelInstance("pose-to-limbs-check", model, new Animations(null), null));
                check("pose");
                check("pose_overlay");
                System.out.println("PASS: Pose-to-Limbs excludes untouched bones, preserves neutral returns, metadata, source poses and overlay layers");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: Pose-to-Limbs regression");
                error.printStackTrace();
            }
            finally
            {
                BBSModClient.getModels().models.remove("pose-to-limbs-check");
                client.scheduleStop();
            }
        }));
    }
}
