package mchorse.bbs_mod.film.capture;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One captured entity: which replay it feeds and what is known about it. Plain data, no game classes. */
public final class CaptureSession
{
    public int entityId;
    public final int replayIndex;
    public final boolean livingEntity;
    public final UUID entityUuid;
    public final boolean playerEntity;
    public final boolean playerNametag;
    public final boolean playerModelForm;

    public final DeathTimeline timeline;
    public final PoseState last = new PoseState();
    public final PoseState death = new PoseState();

    /** Last fire and particle state written, so only changes are recorded; null until the first one. */
    public Boolean lastFire;
    /** Whether the mob was in its aggressive stance when it was last written, null before the first look. */
    public Boolean lastAggressive;
    public Boolean lastParticles;

    public boolean tracksSnowTrail;
    /** The snow layers already written by the trail, by block position. */
    public final Map<Long, Integer> snowLayers = new HashMap<>();

    public CaptureSession(int entityId, int replayIndex, boolean livingEntity)
    {
        this(entityId, replayIndex, livingEntity, null, false, false, false);
    }

    public CaptureSession(int entityId, int replayIndex, boolean livingEntity, UUID entityUuid, boolean playerEntity, boolean playerNametag, boolean playerModelForm)
    {
        this.entityId = entityId;
        this.replayIndex = replayIndex;
        this.livingEntity = livingEntity;
        this.entityUuid = entityUuid;
        this.playerEntity = playerEntity;
        this.playerNametag = playerNametag;
        this.playerModelForm = playerModelForm;
        this.timeline = new DeathTimeline(livingEntity, playerEntity);
    }
}
