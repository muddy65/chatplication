package com.chatplication.client;

import com.chatplication.common.Protocol;
import com.chatplication.common.User;

import javax.swing.SwingUtilities;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Socket layer for the chat client. Owns the TCP connection, speaks the
 * chatplication line protocol, and delivers parsed events to a {@link Listener}
 * on the Swing event thread.
 */
public class ChatSocketClient {

    /** Result of a successful login handshake. */
    public static final class Welcome {
        public final String name;
        public final int id;

        Welcome(String name, int id) {
            this.name = name;
            this.id = id;
        }
    }

    /** Callbacks delivered on the Swing event dispatch thread. */
    public interface Listener {
        void onUserList(List<User> users);
        void onIncoming(String from, int fromId, String text);
        void onSent(String to, String text);
        void onError(String reason);
        void onDisconnected();
    }

    private final String host;
    private final int port;
    private final Object sendLock = new Object();

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private volatile boolean connected;
    private volatile boolean closing;
    private volatile String name;
    private volatile int id;
    private volatile Listener listener;

    public ChatSocketClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public String getName() { return name; }
    public int getId() { return id; }
    public boolean isConnected() { return connected; }

    /**
     * Opens the socket, sends HELLO and waits for the server's WELCOME.
     * Blocking; call off the UI thread.
     */
    public Welcome connect(String requestedName) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 10_000);
            this.socket = s;
            this.in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);

            out.println(Protocol.CMD_HELLO + " " + requestedName);

            String first = in.readLine();
            if (first == null) {
                closeQuietly();
                throw new IOException("Server closed the connection");
            }
            if (first.startsWith(Protocol.RES_ERROR + " ")) {
                closeQuietly();
                throw new IOException(first.substring(Protocol.RES_ERROR.length() + 1));
            }
            if (!first.startsWith(Protocol.RES_WELCOME + " ")) {
                closeQuietly();
                throw new IOException("Unexpected server response");
            }
            String[] p = first.split(" ", 3);
            if (p.length < 3) {
                throw new IOException("Malformed WELCOME response");
            }
            int parsedId;
            try {
                parsedId = Integer.parseInt(p[2].trim());
            } catch (NumberFormatException e) {
                throw new IOException("Malformed WELCOME id", e);
            }
            this.name = p[1];
            this.id = parsedId;
            this.connected = true;

            Thread reader = new Thread(this::readLoop, "chat-socket-reader");
            reader.setDaemon(true);
            reader.start();

            return new Welcome(name, id);
        } catch (IOException e) {
            closeQuietly();
            throw e;
        }
    }

    private void readLoop() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                dispatch(line);
            }
        } catch (IOException ignored) {
        }
        connected = false;
        if (!closing) {
            Listener l = listener;
            if (l != null) {
                SwingUtilities.invokeLater(l::onDisconnected);
            }
        }
    }

    private void dispatch(String line) {
        Listener l = listener;
        if (l == null) return;

        if (line.startsWith(Protocol.RES_USERLIST)) {
            List<User> users = parseUserList(line);
            SwingUtilities.invokeLater(() -> l.onUserList(users));
        } else if (line.startsWith(Protocol.RES_FROM + " ")) {
            String[] p = line.split(" ", 4);
            if (p.length >= 4) {
                int fromId = parseIntSafe(p[2]);
                SwingUtilities.invokeLater(() -> l.onIncoming(p[1], fromId, p[3]));
            }
        } else if (line.startsWith(Protocol.RES_SENT + " ")) {
            String[] p = line.split(" ", 3);
            if (p.length >= 3) {
                SwingUtilities.invokeLater(() -> l.onSent(p[1], p[2]));
            }
        } else if (line.startsWith(Protocol.RES_ERROR + " ")) {
            String reason = line.substring(Protocol.RES_ERROR.length() + 1);
            SwingUtilities.invokeLater(() -> l.onError(reason));
        }
    }

    private static List<User> parseUserList(String line) {
        List<User> result = new ArrayList<>();
        String rest = line.length() > Protocol.RES_USERLIST.length()
                ? line.substring(Protocol.RES_USERLIST.length()).trim()
                : "";
        if (rest.isEmpty()) return result;
        for (String entry : rest.split(",")) {
            String[] parts = entry.split("\\|");
            if (parts.length >= 2) {
                result.add(new User(parts[0], parseIntSafe(parts[1])));
            }
        }
        return result;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return -1; }
    }

    public void sendList() {
        sendLine(Protocol.CMD_LIST);
    }

    public void sendMessage(String to, String text) {
        if (to == null || to.isEmpty() || text == null || text.isEmpty()) return;
        sendLine(Protocol.CMD_TO + " " + to + " " + text);
    }

    private void sendLine(String line) {
        if (!connected) return;
        synchronized (sendLock) {
            if (out != null) {
                out.println(line);
            }
        }
    }

    public void quit() {
        closing = true;
        sendLine(Protocol.CMD_QUIT);
        connected = false;
        closeQuietly();
    }

    private void closeQuietly() {
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }
}
