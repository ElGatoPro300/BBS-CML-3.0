# First-person replay camera bobbing with Iris

Approved scope: fix world and water reflection artifacts while walking during external first-person replay playback. Preserve hand/object bobbing and the stable Film editor camera.

The replay renderWorld wrapper currently bypasses Iris's projection-bobbing redirect. Iris deliberately moves bobbing into the model-view matrix so shader depth reconstruction and reflections agree. BBS instead changes projection and suppresses Iris's native bobView call.

Keep Iris's original operation chain for projection. Apply replay camera motion to the world view rotation result after Iris's operation, premultiplying the camera rotation with the replay view transform. Without shaders, retain the existing projection path. Both paths resolve the same recorded timeline through FirstPersonHandBobbing; the hand renderer continues to own its independent scoped transform.

Affected adapters: GameRendererMixin and FirstPersonHandBobbing. No recording format, UI, localization, shader-pack source, or Gradle changes. Verify live mixin application, matrix order at nonzero camera rotation, disabled bobbing, paused playback, Film editor isolation, and hand matrix restoration, with vanilla, BSL and Complementary.

## Verification (2026-10-07)

- Full Gradle build passed; imports organized and diff whitespace checks passed.
- Fresh isolated Minecraft 1.21.1 client: 83 camera/hand assertions passed with vanilla, BSL 10.1.3 and Complementary Reimagined 5.8.1. Checks cover transform order, bobbing option, paused/seek sampling, stable Film editor, hand restoration after exceptions, third-person exclusion and old recording fallback.
- Live external first-person replay frames: the actual Iris gbuffer projection remained equal within 0.00001 across bobbing off, two recorded walking phases and a held sword. Model-view changed with replay motion. All eight checks across both packs passed without GL errors at capture.
- Reviewed visible-world captures over grass and a water pool in the isolated world, with empty and occupied hands. The water and terrain retain their normal appearance across the sampled walking phases. Initial captures obscured by the loading screen were discarded and repeated with an explicit visible-world assertion.
