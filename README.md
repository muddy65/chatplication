# chatplication

A centralized TCP chat application in plain Java (sockets + Swing, no external libraries).
The server keeps a directory of registered users, so — like WhatsApp — any client can
pick any other online user by name and start chatting.

## Features

- **Server**: user registry, server-assigned IDs, direct message routing (`TO <name> <text>`).
- **GUI client**: WhatsApp-style Swing window
  - sidebar with your profile, search box, and everyone currently online (avatar, id, last message, unread count)
  - chat pane with incoming (white, left) and outgoing (green, right) bubbles, timestamps
  - composer with Enter-to-send and a Send button
  - sign-in dialog for name, server host, and port
  - auto-refreshes the online directory every 4 seconds
- **Console client** kept as a lightweight alternative.
- **Docker** hosting for the server.
- **WiX / jpackage** scripts to build a Windows installer that adds a `chat` command.

## Layout

```
chatplication/
├─ src/main/java/com/chatplication/
│  ├─ common/
│  │  ├─ Protocol.java          shared protocol constants and default endpoints
│  │  └─ User.java              name + server-assigned id
│  ├─ server/
│  │  └─ ChatServer.java        registry + message routing
│  └─ client/
│     ├─ ClientArgs.java        shared CLI / env argument parser
│     ├─ ChatSocketClient.java  socket layer with Listener callbacks (EDT-safe)
│     ├─ ChatWindow.java        WhatsApp-style Swing UI
│     ├─ ChatGuiClient.java     GUI entry point + login dialog
│     └─ ConsoleClient.java     terminal client
├─ Dockerfile                   hosts the server
├─ docker-compose.yml           one-command server deployment
├─ build.ps1                    compile + jpackage app-image (GUI client)
├─ build-msi.bat                compile + jar + WiX MSI (`chat` command)
└─ installer/
   ├─ client.wxs                WiX Toolset v3 installer definition
   └─ chat.cmd                  launcher installed as `chat`
```

## 1. Host the server with Docker

```bash
cd chatplication
docker compose up -d --build
```

The server listens on port `5050`. Check logs with `docker logs -f chatplication-server`.
Stop with `docker compose down`.

Clients connect to the host's IP/hostname on port 5050; make sure that port is reachable
if the server is on a VPS.

## 2. Build the Windows client

### Option A — jpackage app image (`build.ps1`)

Requires a JDK with `jpackage` (the default path is `C:\Program Files\Java\jdk-27.0.1.1\bin`;
override with `-JdkBin`).

```powershell
.\build.ps1
```

Produces `dist_client\ChatClient\ChatClient.exe` — a self-contained GUI client bundle.

### Option B — WiX MSI (`build-msi.bat`)

Requires JDK 8+ and [WiX Toolset v3](https://github.com/wixtoolset/wix3/releases)
(`candle` and `light` on PATH).

```bat
build-msi.bat
```

Produces `build\ChatplicationClient.msi`, which installs `ChatClient.jar` and `chat.cmd`
to `C:\Program Files\Chatplication`, appends that folder to the system `PATH`, and adds a
Start Menu shortcut. After installing, open a **new** terminal and type:

```bat
chat
```

## 3. Using the GUI client

On launch you get a sign-in dialog:

| Field | Default |
|---|---|
| Your name | — (required, letters/digits/`_`/`-`, max 32 chars) |
| Server host | `metro.proxy.rlwy.net` (or `CHAT_HOST` / `--host`) |
| Server port | `47821` (or `CHAT_PORT` / `--port`) |

Once connected, the left sidebar lists every other user online. Click a user to open the
conversation, type in the bottom box, and press **Enter** or **Send**. Incoming messages
from a new user automatically create a chat entry, and unread messages show a count in
the sidebar.

Command-line options (also accepted by the console client):

```bat
chat --host 203.0.113.10 --port 5050 --name Alice
chat 203.0.113.10 5050 Alice
```

### Console client

```bat
java -cp build\classes com.chatplication.client.ConsoleClient --host localhost --port 5050 --name Alice
```

Commands: `/users`, `/chat <name>`, `/back`, `/quit`, or plain text to send to the active contact.

## Protocol

One UTF-8 line per frame.

Client → server:

| Frame | Meaning |
|---|---|
| `HELLO <name>` | Register a unique name; server assigns an ID and replies `WELCOME` |
| `LIST` | Request the online user directory |
| `TO <name> <text>` | Send a message (server replies `SENT` or `ERROR`) |
| `QUIT` | Leave |

Server → client:

| Frame | Meaning |
|---|---|
| `WELCOME <name> <id>` | Login accepted |
| `USERLIST <name>|<id>,...` | Online directory |
| `FROM <senderName> <senderId> <text>` | Incoming message |
| `SENT <recipient> <text>` | Delivery confirmation |
| `ERROR <reason>` | Error (duplicate name, unknown user, invalid input) |

## Plain (non-Docker) run

Compile everything with `javac` (or run `build.ps1`):

```bat
mkdir out
javac -encoding UTF-8 -d out src\main\java\com\chatplication\common\*.java src\main\java\com\chatplication\server\*.java src\main\java\com\chatplication\client\*.java
java -cp out com.chatplication.server.ChatServer 5050
java -cp out com.chatplication.client.ChatGuiClient localhost 5050 Alice
java -cp out com.chatplication.client.ChatGuiClient localhost 5050 Bob
```
