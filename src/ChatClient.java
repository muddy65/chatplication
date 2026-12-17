import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Console chat client (WhatsApp-style directory chat).
 *
 * Usage:
 *   java -jar ChatClient.jar [--host H] [--port P] [--name NAME]
 *   or positional: ChatClient <host> <port> <name>
 *
 * Environment fallbacks: CHAT_HOST (default localhost), CHAT_PORT (default 5050).
 *
 * In-chat commands:
 *   /users          list everyone online on the server
 *   /chat <name>    open a conversation with <name>
 *   /back           close the current conversation
 *   /quit           leave
 *   <anything else> send to the currently selected contact
 */
public class ChatClient {

    private static String host = "metro.proxy.rlwy.net";
    private static int port = 47821;
    private static String name = null;

    private static PrintWriter out;
    private static volatile String activeContact = null;
    private static final Object printLock = new Object();

    public static void main(String[] args) throws Exception {
        parseArgs(args);

        if (name == null) {
            BufferedReader console = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
            System.out.print("Enter your name: ");
            name = console.readLine();
            if (name == null) return;
            name = name.trim();
            if (name.isEmpty()) {
                System.err.println("Name cannot be empty.");
                return;
            }
        }

        try (Socket socket = new Socket(host, port)) {
            System.out.println("Connected to " + host + ":" + port);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);

            out.println("HELLO " + name);

            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        handleServerLine(line);
                    }
                } catch (IOException ignored) {
                }
                synchronized (printLock) {
                    System.out.println("\n[disconnected from server]");
                }
                System.exit(0);
            });
            reader.setDaemon(true);
            reader.start();

            BufferedReader console = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
            String line;
            while ((line = console.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                if (line.equalsIgnoreCase("/quit")) {
                    out.println("QUIT");
                    break;
                } else if (line.equalsIgnoreCase("/users") || line.equalsIgnoreCase("/list")) {
                    out.println("LIST");
                } else if (line.toLowerCase(Locale.ROOT).startsWith("/chat ")) {
                    String target = line.substring(6).trim();
                    if (target.isEmpty()) {
                        echo("Usage: /chat <name>");
                    } else {
                        activeContact = target;
                        echo("Now chatting with " + target + ". Type a message, /back to switch, /users to list.");
                    }
                } else if (line.equalsIgnoreCase("/back")) {
                    if (activeContact != null) {
                        echo("Closed chat with " + activeContact + ".");
                    }
                    activeContact = null;
                } else if (line.equalsIgnoreCase("/help")) {
                    echo("Commands: /users, /chat <name>, /back, /quit");
                } else if (line.startsWith("/")) {
                    echo("Unknown command. Commands: /users, /chat <name>, /back, /quit");
                } else {
                    String target = activeContact;
                    if (target == null) {
                        echo("No contact selected. Use /users to see who is online, then /chat <name>.");
                    } else {
                        out.println("TO " + target + " " + line);
                    }
                }
            }
        } catch (ConnectException e) {
            System.err.println("Could not connect to " + host + ":" + port + " - is the server running?");
        }
    }

    private static void handleServerLine(String line) {
        if (line.startsWith("WELCOME ")) {
            String[] p = line.split(" ", 3);
            echo("Logged in as " + p[1] + " (id " + p[2] + ").");
            echo("Type /users to see who is online, then /chat <name> to start a conversation.");
        } else if (line.startsWith("USERLIST")) {
            String rest = line.length() > 9 ? line.substring(9).trim() : "";
            if (rest.isEmpty()) {
                echo("No users online.");
            } else {
                StringBuilder sb = new StringBuilder("Online users: ");
                String[] entries = rest.split(",");
                for (int i = 0; i < entries.length; i++) {
                    String[] parts = entries[i].split("\\|");
                    if (i > 0) sb.append(", ");
                    sb.append(parts[0]).append(" (id ").append(parts.length > 1 ? parts[1] : "?").append(")");
                }
                echo(sb.toString());
            }
        } else if (line.startsWith("FROM ")) {
            String[] p = line.split(" ", 4);
            if (p.length >= 4) {
                echo(p[1] + " (id " + p[2] + "): " + p[3]);
            }
        } else if (line.startsWith("SENT ")) {
            String[] p = line.split(" ", 3);
            if (p.length >= 3) {
                echo("You -> " + p[1] + ": " + p[2]);
            }
        } else if (line.startsWith("ERROR ")) {
            echo("[server] " + line.substring(6));
        } else {
            echo(line);
        }
    }

    private static void echo(String msg) {
        synchronized (printLock) {
            System.out.println(msg);
        }
    }

    private static void parseArgs(String[] args) {
        String envHost = System.getenv("CHAT_HOST");
        String envPort = System.getenv("CHAT_PORT");
        if (envHost != null && !envHost.isEmpty()) host = envHost;
        if (envPort != null && !envPort.isEmpty()) {
            try { port = Integer.parseInt(envPort); } catch (NumberFormatException ignored) {}
        }

        List<String> positional = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--host") && i + 1 < args.length) {
                host = args[++i];
            } else if (a.equals("--port") && i + 1 < args.length) {
                try { port = Integer.parseInt(args[++i]); } catch (NumberFormatException ignored) {}
            } else if (a.equals("--name") && i + 1 < args.length) {
                name = args[++i];
            } else {
                positional.add(a);
            }
        }
        if (positional.size() >= 1 && name == null) host = positional.get(0);
        if (positional.size() >= 2) {
            try { port = Integer.parseInt(positional.get(1)); } catch (NumberFormatException ignored) {}
        }
        if (positional.size() >= 3 && name == null) name = positional.get(2);
    }
}
