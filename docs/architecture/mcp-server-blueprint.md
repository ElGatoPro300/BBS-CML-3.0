# Native MCP server — blueprint

> **Status: signed off (2026-12-29).** All the phases are implemented (`bbs-tools check mcp_protocol`).
>
> **Decision (2026-12-29):** the MCP server is **native**, in the client side of the core, to reach every editor.
> It replaces the decision of 2026-12-22 (a separate addon) in
> [editor-automation-api-blueprint.md](editor-automation-api-blueprint.md). The API described there stays: it is the
> film part of this server, and addons can still use it.

## 1. Problem

An AI client cannot see or change anything of BBS. The film editor already has
a safe facade, `FilmEditorApi`; the other editors do not, and nothing speaks MCP.

Goal: any AI client that speaks MCP over HTTP, on the same computer, can do what the user can do in BBS, with the same undo, permissions, locks and
synchronization, and only while the user allows it.

## 2. Impact analysis (Phase 0)

| Question | Answer |
|---|---|
| Subsystem | New `mcp` package; new facades beside `api.client.editor`; one settings category; client start and stop |
| Files | More than 5: architecturally significant, so it lands in phases |
| Already exists | See the table of section 3 |
| Blast radius | None while it is off, which is the default. The facades call the paths that the panels use; the risk is in the small extractions from the panels |
| Domain or adapter | Protocol, schemas, permissions and JSON conversion are domain. HTTP, client thread and tools are adapters |

BBS CML 2.2 has no part in this design.

## 3. What there is and what is missing

| Area | Today | Missing |
|---|---|---|
| Films | `FilmEditorApi`, `FilmEdits`, `ValueTree`: complete | Rename, delete, backups (`FilmRepository` has them) |
| Catalog | `EditorCatalogApi` | — |
| Viewport picture | `ViewportCaptureApi`, film editor only | Picture of the other editors or of the whole window |
| Model blocks | `ModelBlockUndoHandler` (snapshots), `ClientNetwork.sendModelBlockForm`, locks | A facade; the undo history is cleared when another block is picked |
| Forms and morph | `ClientNetwork.sendPlayerForm`, form categories | A facade |
| Particles | `UIParticleSchemePanel`: undo by whole snapshots | A facade |
| Model settings | `UIModelSettingsPanel.change(Runnable)`, `ModelSettingsRepository` | A facade |
| Textures and audio | Panels, `Importers`, `AudioRepository` | List, preview and import from a file |
| Video export | `UIFilmRecorder`, `RenderQueue`, `FilmRenderQueueRunner` | Start, progress, result file, cancel |
| World and commands | — | Everything, see phase M5 |

## 4. Design

```
AI client ──HTTP──> McpHttpServer ──> McpDispatcher ──> McpToolRegistry ──> McpTool
                    (adapter)         (domain)          (domain)            (adapter, on the client thread)
                                                                              └─> *EditorApi facades ─> panels, undo, network
```

### 4.1 Classes

| Class | Layer | Role |
|---|---|---|
| `mcp.protocol.McpDispatcher` | domain | Answers both eras: `server/discover`, `initialize`, `tools/list`, `tools/call`, errors |
| `mcp.protocol.McpCall`, `McpVersions` | domain | Reads the envelope, the version and the headers of a message |
| `mcp.tools.McpTool`, `McpToolRegistry`, `McpToolResult` | domain | Name, description, schema, permission and handler; stable order |
| `mcp.rules` | domain | `McpRules`, texts that the user writes for the programs, and `McpLimits`, what BBS refuses |
| `mcp.tools.McpToolRunner` | domain | Permission, rate, schema and confirmation, then the tool |
| `mcp.tools.JsonSchemaBuilder`, `JsonSchemaValidator` | domain | Input schemas without JSON written by hand, and their check |
| `mcp.tools.DataJson` | domain | `BaseType` to and from JSON; numbers take the type of the value they replace |
| `mcp.security.McpAccess`, `McpRateLimit` | domain | Permission groups that are allowed; calls per second |
| `mcp.security.McpRequestGuard`, `McpToken` | domain | Token, `Host`, `Origin`, body size |
| `mcp.server.McpHttpServer` | adapter | `com.sun.net.httpserver` on 127.0.0.1, daemon threads |
| `mcp.server.McpServerManager` | adapter | Start, stop, settings changes and state |
| `mcp.server.ClientThreadCall` | adapter | Runs a tool on the client thread, with a time limit |
| `mcp.tools.*Tools` | adapter | One class per area: `FilmTools`, `ModelBlockTools`... |
| `api.client.editor.*EditorApi` | adapter | New `@Experimental` facades, one per editor, usable by addons too |
| `api.client.events.RegisterMcpToolsEvent` | adapter | Addons such as IRL CAL add their own tools |

Domain classes go in `src/main`, adapters in `src/client`. No Gradle change and no new library: Gson comes with the
game and the HTTP server with Java.

### 4.2 Protocol

- Transport: Streamable HTTP, one `POST` endpoint, `http://127.0.0.1:<port>/mcp`.
- Two eras: **2026-07-28** (stateless: no handshake, version in each request, `resultType`, `ttlMs`, `cacheScope`, the
  headers `Mcp-Method` and `Mcp-Name`) and **2025-11-25** (`initialize`), because many clients still use the old one.
- Answers are plain JSON. There is no event stream in the first version, so a long job (an export) returns an id at
  once and another tool asks for its state.
- A refusal of an editor (`FilmEditorException`) is a tool result with `isError` and its reason, so the AI can correct
  itself. Only protocol mistakes are JSON-RPC errors.

### 4.3 Tools

Few tools, with paths and catalogs, instead of one per button: a long list costs context and confuses the model.

| Group | Tools |
|---|---|
| State | `bbs_status`, `bbs_catalog`, `bbs_describe_model`, `bbs_capture` |
| Films | `film_list`, `film_open`, `film_create`, `film_read`, `film_edit`, `film_keyframes`, `film_save`, `film_history`, `film_playback`, `film_describe_replay` |
| Animation help | `film_pose`, `film_camera_shot` (orbit, dolly, follow, static) |
| Model blocks | `model_block_list`, `model_block_read`, `model_block_edit`, `model_block_history` |
| Forms | `form_describe`, `player_form`, `player_morph` |
| Particles and models | `document_list`, `document_open`, `document_read`, `document_edit`, `document_action` |
| Files | `asset_read`, `asset_write`, `asset_import`, `asset_remove`, `film_rename`, `film_delete` |
| Export | `export_start`, `export_status`, `export_cancel` |
| World | `world_info`, `world_command` |

`film_edit` takes a list of operations and applies them in one `FilmEditorApi.edit`: one undo step for each request.
Reads accept a path and a depth and are cut at a size limit, since a film can be several megabytes.

### 4.4 Security

A local port that can edit is a real attack surface: any web page open in the browser can try to call it.

1. **Off by default**, and turned on by the user in the settings.
2. Listens on `127.0.0.1` only. There is no option to open it to the network.
3. A random token is required in `Authorization: Bearer`, compared in constant time. It lives in a file of its own, not
   in the settings, so sharing settings does not share it. It can be regenerated.
4. `Host` must be the local address and `Origin`, when present, must be allowed; otherwise 403.
5. Permission groups: read, edit, files, export, world. New installs start with read and edit.
6. **Confirmation in game** for deleting, overwriting a file and running commands. It cannot be answered through MCP.
   The user can turn it off in the settings, for files and for commands apart; it is on by default.
7. No tool can read or change the MCP settings, the token or the CDN token.
8. File access stays inside the assets folder, with the real path checked (links included). Importing takes a file from
   outside only after a confirmation.
9. The permissions of the server and the locks of collaborators apply, as they do for the user.
10. Names and texts of films made by others reach the AI as data; the confirmations above limit what a malicious one
    can cause.

### 4.5 Interface

No client is named in the interface: it is just "MCP". A settings section of its own (enabled, port, permission groups), an indicator while a client is active, and a window with the
state, the last calls and a button that copies the connection setup. All of it in `UIKeys` and in the 22 languages.
Descriptions of tools are read by the AI, not by the user, and stay in English as technical identifiers.

## 5. Phases

Each one compiles, is useful by itself and gets its own commits.

| Phase | Content | Done when |
|---|---|---|
| **M0** | Protocol, guard, tool registry, `DataJson`, `McpProtocolCheck` | The check passes without the game |
| **M1** | HTTP server, settings, token, `bbs_status`, catalog, film reads, capture | An AI client connects and sees a film and its picture |
| **M2** | Film edits, playback, history, save; confirmation window; state window | An AI animates a scene and one undo reverts each request |
| **M3** | Facades and tools of model blocks, forms, particles and model settings | Each editor: edit, undo, save, and a second player sees it |
| **M4** | Assets, import and video export | An AI imports a texture and exports a video |
| **M5** | World information and commands | Every command is confirmed in game |
| **M6** | Animation help, `RegisterMcpToolsEvent`, operator guide | An addon adds a tool |

`McpProtocolCheck` is kept: a silent break in the token, the `Origin` check or the permissions would be costly.

## 6. Risks and trade-offs

- **Native instead of addon.** It gains access to the internals and one download; it costs a network surface inside of
  the core, one more system to port to each Minecraft branch and protocol updates tied to releases of BBS. The domain
  layer has no Minecraft imports, so the port is limited to the adapters.
- **Client thread.** Every tool runs there. Large reads are copied on it and turned into JSON outside of it.
- **Java module.** `jdk.httpserver` is in the Java 17 and 25 that the launcher installs and in a JDK 21 (checked). If it is missing, the server
  reports it and stays off.
- **Two games at once** use the same port: the second one reports it and does not start its server.
- **The user edits at the same time.** `FilmEditTransaction` already refuses with `CONFLICT`; the new facades do the same.
- **Quality of the animation** depends on the model. The capture and the animation tools help; they do not guarantee it.
- **Not included:** clicking the interface by coordinates or by element. It would reach everything, but it breaks with
  each change of layout and skips the checks above.

## 7. Decisions of the developer (2026-12-29)

1. World: commands too, confirmed one by one in the game.
2. Edits of films: free, with undo. Only what cannot be undone is confirmed.
3. Branches: only `master` until M2 is tested.
4. Multiplayer: allowed, under the permissions of the server.
5. Clients: generic. No product is named, and the section is called "MCP" in the settings.

## 8. Verification

- Without the game: `McpProtocolCheck` (both eras, bad token, foreign `Origin` and `Host`, large body, permissions,
  JSON both ways), `organize-imports`, `organize-lang --parity`.
- In game, by the user or with their approval: the "Done when" column, a dedicated server with two players, and the
  capture with and without shaders.
