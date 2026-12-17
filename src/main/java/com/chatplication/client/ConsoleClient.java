package com.chatplication.client;

import com.chatplication.common.Protocol;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Console chat client (alternative to the Swing GUI).
 *
 * Usage: java -cp ... com.chatplication.client.ConsoleClient [host] [port] [name]
 * In-chat commands: /users, /chat <name>, /back, /quit
 */
public class ConsoleClient {

    private static PrintWriter out;
    private static volatile String activeContact = null;
    private static final Object printLock = new Object();

    public static void main(String[] args) throws Exception {
        ClientArgs cfg = ClientArgs.parse(args);
        String host = cfg.host;
        int port = cfg.port;
        String name = cfg.name;
        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

        if (name == null) {
            System.out.print("Enter your name: ");
            System.out.flush();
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
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            out.println(Protocol.CMD_HELLO + " " + name);

            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        handleServerLine(line);
                    }
                } catch (IOException ignored) {
                }
                echo("\n[disconnected from server]");
            });
            reader.setDaemon(true);
            reader.start();

            String line;
            while ((line = console.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                if (line.equalsIgnoreCase("/quit")) {
                    out.println(Protocol.CMD_QUIT);
                    break;
                } else if (line.equalsIgnoreCase("/users") || line.equalsIgnoreCase("/list")) {
                    out.println(Protocol.CMD_LIST);
                } else if (line.toLowerCase(Locale.ROOT).startsWith("/chat ")) {
                    String target = line.substring(6).trim();
                    if (target.isEmpty()) {
                        echo("Usage: /chat <name>");
                    } else {
                        activeContact = target;
                        echo("Now chatting with " + target + ". Type a message, /back to switch.");
                    }
                } else if (line.equalsIgnoreCase("/back")) {
                    activeContact = null;
                    echo("Closed current chat.");
                } else if (line.startsWith("/")) {
                    echo("Commands: /users, /chat <name>, /back, /quit");
                } else {
                    String target = activeContact;
                    if (target == null) {
                        echo("No contact selected. Use /users, then /chat <name>.");
                    } else {
                        out.println(Protocol.CMD_TO + " " + target + " " + line);
                    }
                }
            }
        } catch (ConnectException e) {
            System.err.println("Could not connect to " + host + ":" + port + " - is the server running?");
        }
    }

    private static void handleServerLine(String line) {
        if (line.startsWith(Protocol.RES_WELCOME + " ")) {
            String[] p = line.split(" ", 3);
            echo("Logged in as " + p[1] + " (id " + p[2] + "). Type /users to see who is online.");
        } else if (line.startsWith(Protocol.RES_USERLIST)) {
            String rest = line.length() > Protocol.RES_USERLIST.length()
                    ? line.substring(Protocol.RES_USERLIST.length()).trim() : "";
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
        } else if (line.startsWith(Protocol.RES_FROM + " ")) {
            String[] p = line.split(" ", 4);
            if (p.length >= 4) echo(p[1] + " (id " + p[2] + "): " + p[3]);
        } else if (line.startsWith(Protocol.RES_SENT + " ")) {
            String[] p = line.split(" ", 3);
            if (p.length >= 3) echo("You -> " + p[1] + ": " + p[2]);
        } else if (line.startsWith(Protocol.RES_ERROR + " ")) {
            echo("[server] " + line.substring(Protocol.RES_ERROR.length() + 1));
        } else {
            echo(line);
        }
    }

    private static void echo(String msg) {
        synchronized (printLock) {
            System.out.println(msg);
        }
    }
}
