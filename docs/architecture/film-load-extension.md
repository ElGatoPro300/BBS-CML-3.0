# File-backed film load extension

`FilmManager.load` posts the common `FilmLoadEvent` before deserializing a Film.
It resolves native compressed `.dat` first, with `.json` as a fallback. Both
formats are listed; saving uses native `.dat`. Files must remain inside the
manager's resolved folder and cannot exceed 64 MiB on disk.

An addon receives `manager()`, `source()`, `id()` and a defensive `data()` copy.
`replace(destinationId, convertedData)` changes the loaded Film identity as well
as its data; subsequent editor saves therefore use the destination ID. `reject()`
prevents native deserialization. Handlers should respect `isReplaced()` and
`isRejected()` to avoid competing conversions and handle failures explicitly.
The event does not persist files: the owning addon controls its archive and copy.
Listener exceptions are isolated by EventBus; handlers must reject on errors to
avoid allowing failed conversion data through.

Remote LOAD responses include the reserved `_bbs_loaded_id` transport field
(`FilmLoadEvent.LOADED_ID`); FilmRepository honors it when constructing the
client Film. A rejected/missing load returns a non-map sentinel and a null
callback rather than dereferencing a missing Film. This identity transfer is
needed when a conversion opens a different file. Old servers without the field
remain compatible because the requested ID is used as the fallback.

The extension contains no CML 2 mapping rules and registers no built-in UI text.
Converters remain optional addons. Without a handler ordinary native loading
retains its identity and serialized data. The event is additive to addon API 2;
addons compiled against it require a host build that includes the class.

Verification: the CML build passed. The converter addon verified native and JSON
loads, modern bypass, disabled conversion, ambiguous rejection and explicit
approval, original fingerprints, edited-copy reuse and changed-source copies in
the client. The Films editor opened, saved and reloaded a converted copy inside
an isolated integrated world. Remote identity construction was checked locally;
a dedicated multiplayer session has not been exercised for this extension.
