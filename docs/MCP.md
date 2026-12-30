# The MCP server of BBS CML

BBS can let an AI program use its editors: read and animate films, look at the result, change model blocks, particles
and models, and more. It speaks the Model Context Protocol (MCP), so any program or editor that takes an MCP server by
HTTP works.

## Connect a program

1. Open the settings of BBS, section **MCP**, and turn on the server. The line below the options says whether it listens.
2. Press **Copy setup** and paste it in the MCP configuration of your program. It holds the address and the token:

```json
{
  "mcpServers": {
    "bbs": {
      "type": "http",
      "url": "http://127.0.0.1:25585/mcp",
      "headers": { "Authorization": "Bearer <token>" }
    }
  }
}
```

Programs name these fields in their own way. If yours does not take this text, give it the address and the header
`Authorization` by hand.

3. Open a world. The first thing for the AI to call is `bbs_status`.

## What it can do

Reading is always allowed. The rest is up to the permissions of the same section:

| Permission | Default | Lets a program |
|---|---|---|
| Editing | On | Change films, model blocks, morphs, particles and model settings. It can be undone |
| Files | Off | Write, import and remove files of the assets folder; rename and delete films. **Each call is confirmed** |
| Exporting | Off | Record the open film as a video |
| Commands | Off | Run Minecraft commands with your permissions. **Each one is confirmed** |

- **Accept files automatically** and **Accept commands automatically** skip these confirmations. Both are off. With them
  a program can delete films or change the world without asking you, so turn them on only for one that you trust, and
  off again when it is done.
- A confirmation opens a window in BBS with all that the program asks for. Only its button accepts. Closing it, or
  50 seconds without an answer, is a no.
- An icon in the menu bar shows that a program is using BBS now. Press it to see the latest calls.
- Files that are replaced or removed go to `mcp_removed`, in the local folder of BBS of this game, by date. Nothing empties that folder.
- On a server, a program can do what you can do there, and nothing more.

## Rules

In the same section, **General rules** and **Rules of this world** hold what you want every program to know: how you
name things, which easing you like, to look at the result before it says that it is done.

- Programs get the general ones when they connect, and both with `bbs_status`. The ones of the world win.
- They are advice. A program reads them and usually follows them, but nothing forces it to.
- Each text can be as long as you want, but only its first 8000 characters are sent. Short rules are followed better.
- They are saved in `mcp_rules.md` and in the folder `mcp_rules`, in the local folder of BBS of this game. They do not go
  with the world, so one that you download cannot bring rules of others. Renaming the folder of a world leaves its rules behind.
- No tool can change them.

## Limits

Limits do hold: BBS refuses the call, whatever the permissions and the automatic acceptance say. They are lists
separated by commas, and an empty one limits nothing.

| Option | What it does |
|---|---|
| Protected films | These films, and all the films inside of these folders, cannot be changed, renamed or deleted. They can be read |
| Only these folders | Files can only be written, imported and removed inside of these folders of the assets |
| Only these commands | Only these can run. `time` lets all of its forms run, and `weather clear` only that one |

- Some commands run others or change films: `execute`, `function`, `schedule`, `return` and the ones of BBS. Letting them
  run opens more than their name says.
- The folders are for the file tools. The particle and model editors save their own files with the editing permission.
- `/bbs system config` cannot change the MCP section, nor the video one while the server is on.

## Security

- The server is off until you turn it on, and only takes connections of this computer.
- The token is the key: whoever has it can use the server. Do not share the setup. It is kept in `mcp_token.txt`, in the
  local folder of BBS of this game, and never in the settings. **New token** locks out every program that had the old one.
- Web pages cannot use the server, even with the browser open on the same computer.
- No tool reads or changes the settings of the server.
- Films, assets and names made by others can hold text that tries to give orders to an AI. Look at what a confirmation
  says before you accept it.

## Problems

| What happens | What to do |
|---|---|
| The port is in use | Another program, or another game with BBS, has it. Choose another port and copy the setup again |
| The program answers 401 | The token changed. Copy the setup again |
| The program answers 403 | It connects through a web page or with another name for this computer. Use `127.0.0.1` |
| An edit says `EDITOR_CLOSED` | The film editor has to be on screen |
| A capture says that the game is not drawing | The window of the game is minimized |

An addon can add its own tools: see [ADDONS.md](ADDONS.md).
