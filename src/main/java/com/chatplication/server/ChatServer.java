package com.chatplication.server;

import com.chatplication.common.Protocol;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Centralised chat server with a user directory.
 *
 * Clients register with a unique name and receive an ID. Any registered
 * client can look up who is online and message any other online client.
 *
 * Protocol (one UTF-8 line per frame):
 *   Client -> Server : HELLO <name>
 *                      LIST
 *                      TO <recipient> <text>
 *                      QUIT
 *   Server -> Client : WELCOME <name> <id>
 *                      USERLIST <name>|<id>,<name>|<id>,...
 *                      FROM <senderName> <senderId> <text>
 *                      SENT <recipient> <text>
 *                      ERROR <reason>
 *
 * Run: java com.chatplication.server.ChatServer [port]
 */
public class ChatServer {

    private final ServerSocket serverSocket;
    private final Object lock = new Object();
    /** key = lowercase name -> handler */
    private final Map<String, ClientHandler> users = new LinkedHashMap<>();
    private int nextId = 1;

    public ChatServer(int port) throws IOException {
        this.serverSocket = new ServerSocket(port);
    }

    public void start() {
        System.out.println("[server] listening on port " + serverSocket.getLocalPort());
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket);
                Thread t = new Thread(handler, "client-" + socket.getPort());
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    System.err.println("[server] accept failed: " + e.getMessage());
                }
            }
        }
    }

    private class ClientHandler implements Runnable {
        private final Socket socket;
        private final BufferedReader in;
        private final PrintWriter out;
        private final Object writeLock = new Object();
        private volatile String name;
        private volatile int id;
        private volatile boolean closed;

        ClientHandler(Socket socket) throws IOException {
            this.socket = socket;
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        }

        void send(String line) {
            synchronized (writeLock) {
                if (!closed) {
                    out.println(line);
                }
            }
        }

        @Override
        public void run() {
            try {
                String hello = in.readLine();
                if (hello == null || !hello.startsWith(Protocol.CMD_HELLO + " ")) {
                    send(Protocol.RES_ERROR + " expected HELLO <name>");
                    return;
                }
                String requested = hello.substring(Protocol.CMD_HELLO.length() + 1).trim();
                if (!isValidName(requested)) {
                    send(Protocol.RES_ERROR + " invalid name (1-32 chars, letters/digits/_/- only)");
                    return;
                }

                synchronized (lock) {
                    String key = requested.toLowerCase(Locale.ROOT);
                    if (users.containsKey(key)) {
                        send(Protocol.RES_ERROR + " name '" + requested + "' is already taken");
                        return;
                    }
                    this.name = requested;
                    this.id = nextId++;
                    users.put(key, this);
                }
                send(Protocol.RES_WELCOME + " " + name + " " + id);
                System.out.println("[server] registered " + name + "#" + id);

                String line;
                while (!closed && (line = in.readLine()) != null) {
                    if (line.equals(Protocol.CMD_LIST)) {
                        send(buildUserList());
                    } else if (line.startsWith(Protocol.CMD_TO + " ")) {
                        handleDirectMessage(line.substring(Protocol.CMD_TO.length() + 1));
                    } else if (line.equals(Protocol.CMD_QUIT)) {
                        break;
                    } else if (!line.isEmpty()) {
                        send(Protocol.RES_ERROR + " unknown command");
                    }
                }
            } catch (IOException e) {
                // client dropped; handled in finally
            } finally {
                disconnect();
            }
        }

        private void handleDirectMessage(String rest) {
            int space = rest.indexOf(' ');
            if (space <= 0) {
                send(Protocol.RES_ERROR + " usage: TO <name> <message>");
                return;
            }
            String targetKey = rest.substring(0, space).toLowerCase(Locale.ROOT);
            String text = rest.substring(space + 1);
            ClientHandler recipient;
            synchronized (lock) {
                recipient = users.get(targetKey);
            }
            if (recipient == null) {
                send(Protocol.RES_ERROR + " user '" + rest.substring(0, space) + "' is not online");
                return;
            }
            recipient.send(Protocol.RES_FROM + " " + name + " " + id + " " + text);
            send(Protocol.RES_SENT + " " + recipient.name + " " + text);
            System.out.println("[server] " + name + "#" + id + " -> " + recipient.name + "#" + recipient.id + ": " + text);
        }

        private String buildUserList() {
            StringBuilder sb = new StringBuilder(Protocol.RES_USERLIST + " ");
            synchronized (lock) {
                boolean first = true;
                for (ClientHandler h : users.values()) {
                    if (h.closed) continue;
                    if (!first) sb.append(',');
                    sb.append(h.name).append('|').append(h.id);
                    first = false;
                }
            }
            return sb.toString();
        }

        private void disconnect() {
            if (closed) return;
            closed = true;
            try { socket.close(); } catch (IOException ignored) {}
            synchronized (lock) {
                if (name != null) {
                    users.remove(name.toLowerCase(Locale.ROOT), this);
                }
            }
            if (name != null) {
                System.out.println("[server] " + name + "#" + id + " disconnected");
            }
        }
    }

    private static boolean isValidName(String s) {
        if (s == null || s.isEmpty() || s.length() > 32) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = Character.isLetterOrDigit(c) || c == '_' || c == '-';
            if (!ok) return false;
        }
        return true;
    }

    public static void main(String[] args) throws IOException {
        int port = Protocol.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                int parsed = Integer.parseInt(args[0]);
                if (parsed >= 1 && parsed <= 65535) {
                    port = parsed;
                } else {
                    System.err.println("Port out of range (1-65535), using " + Protocol.DEFAULT_PORT);
                }
            } catch (NumberFormatException e) {
                System.err.println("Invalid port, using " + Protocol.DEFAULT_PORT);
            }
        }
        new ChatServer(port).start();
    }
}
