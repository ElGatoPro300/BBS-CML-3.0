# BBS CML 3.0 Wire Protocol (Plugin Companion Reference)

This document describes the core `CustomPayload` channels (`bbs:*`) used between a Minecraft 1.21.1 BBS client and a server. Server plugins on Paper, Spigot, Velocity, or lightweight Fabric companions can implement subsets of this protocol without installing the full BBS mod on the server.

---

## 1. Handshake & Detection

| Channel | Direction | Payload | Purpose |
| --- | --- | --- | --- |
| `bbs:c6` | S2C | Empty buffer | Signals that the server supports BBS networking (`ClientNetwork.isIsBBSModOnServer() == true`). |

> **Important**: Until a client receives `bbs:c6`, it operates in **Local Mode** (`LOCAL_VANILLA_SERVER`): films are stored locally per server under `data/servers/<server_key>/films`, morphs are applied visually on the local player only, and the client sends **zero** `bbs:*` packets to the server.

If a companion plugin sends `bbs:c6` on player join, the client will start sending C2S packets for features the user triggers (such as morphs). Companion plugins should only send `bbs:c6` if they handle (or safely ignore) incoming `bbs:s*` channels.

---

## 2. `PacketCrusher` Chunking Format

Large payloads (forms, film data, recorded actions) are split into chunks of at most `30,000` bytes by `PacketCrusher`. Every crushed packet starts with a 16-byte big-endian header:

| Field | Type | Description |
| --- | --- | --- |
| `id` | `int32` | Per-sender transfer ID (starts at `0`, monotonically increasing). |
| `index` | `int32` | Zero-based chunk index (`0 .. total - 1`). |
| `total` | `int32` | Total number of chunks (`1 .. 8192`). |
| `size` | `int32` | Byte length of this chunk's data (`0 .. 30000`). |
| `chunk` | `byte[size]` | Raw payload slice. |
| `trailer` | *channel-specific* | Appended after `chunk` (only consumed when `index == total - 1`). |

- **Null/empty sentinel**: An empty payload is transmitted as a 1-byte array `{ 69 }` (`0x45`), decoded back to `null` / empty on reassembly.
- **Data encoding**: Serialized BBS `BaseType` (`MapType`, `ListType`, etc.) uses BBS binary data storage (`DataStorageUtils.writeToBytes` / `readFromBytes`).

---

## 3. Core Channels for Companion Plugins

### Morphs (Player Forms)

| Channel | Direction | Format | Description |
| --- | --- | --- | --- |
| `bbs:s3` | C2S | Crushed `MapType` (form data, empty map = demorph), no trailer | Client requests changing its own morph. |
| `bbs:c2` | S2C | Crushed `MapType` (form data), trailer: `int32 entityId` | Server broadcasts a player's morph to tracking clients. |

A lightweight morph-relay plugin can receive `bbs:s3` from a player, re-broadcast the reassembled bytes on `bbs:c2` with `player.getEntityId()` in the trailer to nearby players (including the sender), and cache the latest bytes per player to send when another player enters tracking range.

### Animation State Triggers

| Channel | Direction | Format | Description |
| --- | --- | --- | --- |
| `bbs:s10` | C2S | `String triggerId`, `int32 type` (`0` = morph, `1` = main hand, `2` = off hand) | Client triggered an animation state hotkey. |
| `bbs:c8` | S2C | `int32 entityId`, `String triggerId`, `int32 type` | Server broadcasts the animation trigger to tracking clients. |

### Film Playback Control

| Channel | Direction | Format | Description |
| --- | --- | --- | --- |
| `bbs:c3` | S2C | Crushed `MapType` (film data), trailer: `String filmId`, `boolean withCamera` | Tells a client to start playing a film. |
| `bbs:c5` | S2C | `String filmId` | Tells a client to stop playing a film. |
| `bbs:c14` | S2C | `String filmId` | Toggles pause on a currently playing film. |

---

## 4. Reference Implementations in Repo

- Channel IDs and codecs: [ServerNetwork.java](../src/main/java/mchorse/bbs_mod/network/ServerNetwork.java)
- Client receivers & local-mode guards: [ClientNetwork.java](../src/client/java/mchorse/bbs_mod/network/ClientNetwork.java)
- Chunking implementation: [PacketCrusher.java](../src/main/java/mchorse/bbs_mod/network/PacketCrusher.java)
