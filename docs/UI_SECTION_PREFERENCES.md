# Section preferences

`UISection` remembers its expanded state in the existing local editor layout preferences (`editor.layout.sections`). No film, replay, form or keyframe data changes. A user choice applies to other instances in the same editor context and survives restarting the client.

The preference path includes named editor ancestors, ancestor sections, a stable title key and an occurrence number for repeated section titles. Generic framework containers and scroll wrappers do not participate, so horizontal and vertical clip layouts share preferences. Translated titles use their localization keys, never their displayed text. Formatted section labels use the underlying key rather than selection-dependent arguments.

Sections without a saved choice retain their initial expanded state. Restoration occurs when sizing a mounted, visible section, or on first display or header interaction, and does not invoke toggle callbacks or write constructor defaults. Restoring before measuring the scroll content avoids stale scroll ranges. Existing accordion animations continue on user interaction; restoration itself is immediate.

For dynamic or unnamed sections, use `section.stateId("stable_local_id")`. This id replaces the title component within the existing editor/section scope; it is an identifier rather than a UI label. Per-bone form panels use their existing section ids. Addons using `UISection` inherit persistence and can supply their own local ids.

Existing settings without a `sections` map load normally. Section edits use the Value notification mechanism and the existing delayed settings save, like dock layout and splitter preferences.
