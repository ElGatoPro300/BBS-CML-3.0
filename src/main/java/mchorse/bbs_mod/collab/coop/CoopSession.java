package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure domain representation of a cooperative recording session, its phase state,
 * claimed replay slots, and submitted takes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CoopSession
{
    public static final int PHASE_PICKING = 0;
    public static final int PHASE_RECORDING = 1;

    public static final int END_MERGED = 0;
    public static final int END_HOST_LEFT = 1;
    public static final int END_ALL_DENIED = 2;
    public static final int END_EXPIRED = 3;
    public static final int END_TIMEOUT = 4;
    public static final int END_HOST_DISBAND = 5;
    public static final int END_BRANCH_SWITCH_FAILED = 6;

    public static final long RECORDING_TIMEOUT_MS = 30L * 60L * 1000L;
    public static final long FILM_LOCK_GRACE_MS = 30_000L;

    public enum Phase
    {
        INVITING,
        PICKING,
        RECORDING
    }

    public static final class Member
    {
        public final UUID uuid;
        public final String name;
        public int pick = -1;

        public Member(UUID uuid, String name)
        {
            this.uuid = uuid;
            this.name = name;
        }
    }

    /** The actions (hits, blocks, items...) that the server recorded of a player during their take. */
    public static final class RecordedActions
    {
        public final int tick;
        public final Clips clips;

        public RecordedActions(int tick, Clips clips)
        {
            this.tick = tick;
            this.clips = clips;
        }
    }

    public static final class MergedTake
    {
        public final int replayIndex;
        public final MapType data;
        public final RecordedActions actions;

        public MergedTake(int replayIndex, MapType data, RecordedActions actions)
        {
            this.replayIndex = replayIndex;
            this.data = data;
            this.actions = actions;
        }
    }

    public final long id;
    public final String filmId;
    public final UUID host;
    public final String branch;
    public final int replayCount;
    public final long deadline;

    public final Map<UUID, Member> members = new LinkedHashMap<>();
    public final Map<UUID, Member> invited = new LinkedHashMap<>();
    public final Set<UUID> pendingData = new HashSet<>();
    public final Map<UUID, RecordedActions> recordedActions = new HashMap<>();
    public final Map<UUID, MergedTake> received = new LinkedHashMap<>();

    public Phase phase = Phase.INVITING;
    public long recordingStartedAt;

    public CoopSession(long id, String filmId, UUID host, String branch, int replayCount, long deadline)
    {
        this.id = id;
        this.filmId = filmId;
        this.host = host;
        this.branch = branch;
        this.replayCount = replayCount;
        this.deadline = deadline;
    }

    public boolean isRecording()
    {
        return this.phase == Phase.RECORDING;
    }

    public boolean isPicking()
    {
        return this.phase == Phase.PICKING;
    }

    public int wirePhase()
    {
        return this.phase == Phase.RECORDING ? PHASE_RECORDING : PHASE_PICKING;
    }

    public boolean allMembersPicked()
    {
        if (this.members.isEmpty())
        {
            return false;
        }

        for (Member member : this.members.values())
        {
            if (member.pick < 0)
            {
                return false;
            }
        }

        return true;
    }

    public boolean claimReplay(UUID playerId, int index)
    {
        if (!this.isPicking() || !this.members.containsKey(playerId))
        {
            return false;
        }

        Member member = this.members.get(playerId);

        if (index == -1)
        {
            member.pick = -1;

            return true;
        }

        if (index < 0 || index >= this.replayCount)
        {
            return false;
        }

        for (Member other : this.members.values())
        {
            if (!other.uuid.equals(playerId) && other.pick == index)
            {
                return false;
            }
        }

        member.pick = index;

        return true;
    }

    public Set<UUID> collectAllParticipants()
    {
        Set<UUID> participants = new HashSet<>();

        participants.addAll(this.members.keySet());
        participants.addAll(this.invited.keySet());
        participants.addAll(this.received.keySet());

        return participants;
    }

    public Set<UUID> collectRecordingParticipants()
    {
        Set<UUID> participants = new HashSet<>(this.received.keySet());

        participants.addAll(this.members.keySet());

        return participants;
    }
}
