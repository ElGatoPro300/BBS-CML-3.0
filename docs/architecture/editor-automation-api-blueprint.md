# Editor automation API — blueprint

> **Decision (2026-12-22):** the MCP server lives in a **separate addon**, not in core. Core only gives
> the entry points that such an addon needs, all marked `@Experimental`. Nothing here opens a port,
> starts a thread of its own or knows about MCP, so scripts and importers can use it too.

## 1. Problem

An addon that drives the film editor from outside had to reach into `UIFilmPanel`, `UIFilmUndoHandler`
and the repositories. It is easy to get wrong: an addon that pushes a `ValueChangeUndo` by hand skips
`UIFormUndoHandler#submitUndo`, which is what tells the server and the collaborators about the change.

## 2. Classes

| Class | Layer | Role |
|---|---|---|
| `api.values.ValueTree`, `ValueNode` | domain | Discover and read any value by path |
| `api.values.ValueTreeDiff` | domain | The smallest set of values that turns one film into another |
| `api.film.FilmEdits` | domain | Set by path, add clips, find channels, insert and remove keyframes |
| `api.client.editor.FilmEditorApi` | client | Facade: open, create, read, edit, save, undo, playback, selection |
| `api.client.editor.FilmEditTransaction` | client | One edit: draft, diff, apply, roll back, one undo step |
| `api.client.editor.FilmDocuments` | client | Listing, reading, opening and creating films |
| `api.client.editor.FilmEditorException` | client | Refusals with a `Reason` the addon can translate |
| `api.client.editor.EditorCatalogApi`, `ModelDescription` | client | Forms, clips, keyframe types, models, bones, assets |
| `api.client.editor.ViewportCaptureApi` | client | PNG of the film viewport |

Changed: `CollabFilmSyncClient` (its editor refresh is shared), `FilmThumbnailCapture` and
`FilmThumbnailCodec` (size limit as an argument, PNG bytes).

## 3. How an edit works

1. Refuse when the editor is not on screen, the film is locked or read only, a take or an export runs,
   or an addon owns the document through `bindEdits`.
2. The callback edits a **draft**. If it throws, the open film was never touched.
3. The draft is compared with a baseline loaded the same way, so migrations are not taken for changes.
4. Each changed value is applied between `preNotify` and `postNotify`. A failure restores them all.
5. `submitUndo()` makes one undo step and queues the server and collaboration sync, as for a UI edit.

## 4. Left to the addon

Transport, token, `Origin`/`Host` checks, read-only mode, tool names and schemas, tool confirmation
and response size limits. World actions, commands and web access are not part of this API.

## 5. Risks

* An edit copies the film twice: fine per tool call, not per frame. Group changes in one `edit`.
* `fromData` is lenient: a wrong type can be ignored. `FilmEdits.set` returns the resulting data.
* A film with a different number of clips or replays is one change of the whole list.

## 6. To verify in game

One `edit` gives one undo and one redo; a selected clip or replay survives; adding and removing replays;
a second collaborator sees the change; capture with and without shaders; open and create from the world.
