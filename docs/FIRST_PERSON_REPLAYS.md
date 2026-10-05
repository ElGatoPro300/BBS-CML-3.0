# First-person replay hands

First-person playback uses the replay's walking phase and stride to move both
hands and held items. Outside the Film editor, the same movement also applies
to the camera. Inside the Film editor, the camera stays stable. This follows Minecraft's
**View Bobbing** option; switching it off disables the hand movement too.

New player recordings store the vanilla walk distance and stride amplitude in
`player_walk_distance` and `player_stride_distance`. These animation metadata
channels are saved with the replay, without adding tracks to the editor.

Older recordings reconstruct the movement from their position, velocity,
grounded state and action tracks. This is an approximation because those
recordings do not contain the original stride. Seeking, pausing and looping use
the replay clock rather than accumulating render-frame movement. Editing
keyframes invalidates the reconstruction cache.

The hand transform surrounds the shared held-item render pass, including Iris,
and restores its matrix afterward. The camera transform applies only to the
world pass, so it cannot add the same movement to the hands twice. Normal gameplay and third-person playback
retain their existing rendering. A cached, closed Film editor cannot override
the clock used by external playback.

## Verification

The standalone timeline checks cover seeks, pauses, loops, stopping, airborne
movement, teleports and cache invalidation:

```powershell
javac --release 21 -d build/hand-bobbing src/main/java/mchorse/bbs_mod/film/replays/runtime/HandBobbingTimeline.java tools/checks/HandBobbingTimelineCheck.java
java -cp build/hand-bobbing HandBobbingTimelineCheck
```

Client checks with shaders enabled and disabled verify replay binding, render
interpolation, pause and seek sampling, the Minecraft option, camera isolation,
matrix restoration even on renderer failure, metadata recording and
serialization, and legacy fallback. Dedicated-server timing and every shader
pack have not been tested.
