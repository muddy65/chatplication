import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Centralised chat server with a user directory.
 *
 * Clients register with a unique name and receive an ID. Any registered
 * client can look up who is online and message any other online client,
 * like a simple WhatsApp-style directory.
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
 * Run: java ChatServer [port]      (default port 5050)
 */
public class ChatServer {

    public static final int DEFAULT_PORT = 5050;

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
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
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
                if (hello == null || !hello.startsWith("HELLO ")) {
                    send("ERROR expected HELLO <name>");
                    return;
                }
                String requested = hello.substring("HELLO ".length()).trim();
                if (!isValidName(requested)) {
                    send("ERROR invalid name (1-32 chars, letters/digits/_/- only)");
                    return;
                }

                synchronized (lock) {
                    String key = requested.toLowerCase(Locale.ROOT);
                    if (users.containsKey(key)) {
                        send("ERROR name '" + requested + "' is already taken");
                        return;
                    }
                    this.name = requested;
                    this.id = nextId++;
                    users.put(key, this);
                }
                send("WELCOME " + name + " " + id);
                System.out.println("[server] registered " + name + "#" + id);

                String line;
                while (!closed && (line = in.readLine()) != null) {
                    if (line.equals("LIST")) {
                        send(buildUserList());
                    } else if (line.startsWith("TO ")) {
                        handleDirectMessage(line.substring(3));
                    } else if (line.equals("QUIT")) {
                        break;
                    } else if (!line.isEmpty()) {
                        send("ERROR unknown command");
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
                send("ERROR usage: TO <name> <message>");
                return;
            }
            String targetKey = rest.substring(0, space).toLowerCase(Locale.ROOT);
            String text = rest.substring(space + 1);
            ClientHandler recipient;
            synchronized (lock) {
                recipient = users.get(targetKey);
            }
            if (recipient == null) {
                send("ERROR user '" + rest.substring(0, space) + "' is not online");
                return;
            }
            recipient.send("FROM " + name + " " + id + " " + text);
            send("SENT " + recipient.name + " " + text);
            System.out.println("[server] " + name + "#" + id + " -> " + recipient.name + "#" + recipient.id + ": " + text);
        }

        private String buildUserList() {
            StringBuilder sb = new StringBuilder("USERLIST ");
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
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); }
            catch (NumberFormatException e) { System.err.println("Invalid port, using " + DEFAULT_PORT); }
        }
        new ChatServer(port).start();
    }
}
