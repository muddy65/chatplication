# chatplication

A centralized TCP chat application in plain Java (sockets only, no external libraries).
The server keeps a directory of registered users, so — like WhatsApp — any client can
pick any other online user by name and start chatting.

## Layout

```
chatplication/
├─ src/ChatServer.java        server: registry + message routing
├─ src/ChatClient.java        console client (the `chat` command)
├─ Dockerfile                 hosts the server
├─ docker-compose.yml         one-command server deployment
├─ build.bat                  compile server + client classes
├─ build-msi.bat              compile client, build jar, build WiX MSI
└─ installer/
   ├─ client.wxs              WiX Toolset v3 installer definition
   └─ chat.cmd                launcher installed as `chat`
```

## 1. Host the server with Docker

```bash
cd chatplication
docker compose up -d --build
```

The server listens on port `5050`. Check it with `docker logs -f chatplication-server`.

To stop: `docker compose down`.

Clients on other machines connect to the host's IP/hostname on port 5050.
Make sure port 5050 is reachable (security group / firewall) if hosting on a VPS.

## 2. Build the Windows installer (WiX)

Requires JDK 8+ and [WiX Toolset v3](https://github.com/wixtoolset/wix3/releases)
(`candle` and `light` on PATH).

```bat
build-msi.bat
```

This produces `build\ChatplicationClient.msi`, which:

- installs `ChatClient.jar` and `chat.cmd` into `C:\Program Files\Chatplication`
- appends that folder to the system `PATH`
- adds a Start Menu shortcut

Run the MSI, open a **new** terminal, and type:

```bat
chat
```

## 3. Using the client

`chat` prompts for your name, connects to `localhost:5050` by default, and logs you in.

```bat
chat                                      :: connect to localhost:5050, prompt for name
chat --host 203.0.113.10 --port 5050 --name Alice
chat 203.0.113.10 5050 Alice              :: positional form
```

You can also set `CHAT_HOST` / `CHAT_PORT` environment variables instead of flags.

### In-chat commands

| Command | What it does |
|---|---|
| `/users` (or `/list`) | Show everyone online and their server-assigned IDs |
| `/chat <name>` | Open a conversation with `<name>` |
| `/back` | Close the current conversation |
| `/quit` | Leave the server |
| `<text>` | Send `<text>` to the currently selected contact |

Example session:

```
> /users
Online users: Alice (id 1), Bob (id 2), Carol (id 3)
> /chat Bob
Now chatting with Bob. Type a message, /back to switch, /users to list.
> hi Bob
You -> Bob: hi Bob
Bob (id 2): hey Alice
```

If you message someone who is offline you get
`[server] user 'Bob' is not online`. Names are unique and case-insensitive.

## Protocol

One UTF-8 line per frame.

Client → server:

| Frame | Meaning |
|---|---|
| `HELLO <name>` | Register a unique name; server assigns an ID |
| `LIST` | Request the online user directory |
| `TO <name> <text>` | Send a message to that user |
| `QUIT` | Leave |

Server → client:

| Frame | Meaning |
|---|---|
| `WELCOME <name> <id>` | Login accepted |
| `USERLIST <name>|<id>,...` | Online directory |
| `FROM <senderName> <senderId> <text>` | Incoming message |
| `SENT <recipient> <text>` | Echo confirming delivery to the server |
| `ERROR <reason>` | Error (duplicate name, unknown user, etc.) |

## Plain (non-Docker) run

```bat
build.bat
java -cp out ChatServer 5050
java -cp out ChatClient localhost 5050 Alice
java -cp out ChatClient localhost 5050 Bob
```
