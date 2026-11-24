package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

import java.util.UUID;

/**
 * One ordered channel-overlay binding on a modifier instance (Replay/Properties
 * or Clip workspace). Multiple bindings may share the same {@link #targetPath}
 * with different channel/bone selections ({@code bindingId} stays stable across
 * reorder). Clip kinds also store {@link #clipId}.
 */
public class ModifierReplayBinding extends ValueGroup
{
    public final ValueString bindingId = new ValueString("binding_id", UUID.randomUUID().toString());
    public final ValueString kind = new ValueString("kind", ModifierReplayBindingKind.NUMERIC_TRACK.id);
    /** Channel / form-value path (e.g. {@code shape_keys/smile}, {@code pose}). */
    public final ValueString targetPath = new ValueString("target_path", "");
    /**
     * Stable camera-clip identity for {@link ModifierReplayBindingKind#CLIP_NUMERIC_TRACK}.
     * Empty for Replay/Properties kinds.
     */
    public final ValueString clipId = new ValueString("clip_id", "");
    /** UI metadata: timeline family or form section id (icon/color/label). */
    public final ValueString timelineFamily = new ValueString("timeline_family", "");
    /**
     * Numeric/bool channel ids or pose transform component ids (T/R/S/P),
     * depending on {@link #kind}.
     */
    public final ValueStringKeys channels = new ValueStringKeys("channels");
    /** Pose-track bone names (no body-part paths). Empty for non-pose kinds. */
    public final ValueStringKeys bones = new ValueStringKeys("bones");

    public ModifierReplayBinding(String id)
    {
        super(id);

        this.add(this.bindingId);
        this.add(this.kind);
        this.add(this.targetPath);
        this.add(this.clipId);
        this.add(this.timelineFamily);
        this.add(this.channels);
        this.add(this.bones);
    }

    public ModifierReplayBinding()
    {
        this("");
    }

    public ModifierReplayBindingKind getKind()
    {
        return ModifierReplayBindingKind.fromId(this.kind.get());
    }

    public void setKind(ModifierReplayBindingKind kind)
    {
        this.kind.set(kind == null ? ModifierReplayBindingKind.NUMERIC_TRACK.id : kind.id);
    }

    public void regenerateBindingId()
    {
        this.bindingId.set(UUID.randomUUID().toString());
    }

    public boolean isClipNumericTrack()
    {
        return this.getKind() == ModifierReplayBindingKind.CLIP_NUMERIC_TRACK;
    }
}
