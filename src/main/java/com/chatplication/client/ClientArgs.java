package com.chatplication.client;

import com.chatplication.common.Protocol;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared command-line and environment configuration parser for GUI and console clients.
 * Supports {@code --host}, {@code --port}, {@code --name}, positional
 * {@code <host> <port> <name>}, and {@code CHAT_HOST} / {@code CHAT_PORT} env vars.
 */
final class ClientArgs {

    final String host;
    final int port;
    final String name;

    private ClientArgs(String host, int port, String name) {
        this.host = host;
        this.port = port;
        this.name = name;
    }

    static ClientArgs parse(String[] args) {
        String host = Protocol.CLIENT_DEFAULT_HOST;
        int port = Protocol.CLIENT_DEFAULT_PORT;
        String name = null;

        String envHost = System.getenv("CHAT_HOST");
        String envPort = System.getenv("CHAT_PORT");
        if (envHost != null && !envHost.isEmpty()) host = envHost;
        port = parsePort(envPort, port);

        boolean hostFlag = false;
        boolean portFlag = false;
        boolean nameFlag = false;

        List<String> positional = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--host") && i + 1 < args.length) {
                host = args[++i];
                hostFlag = true;
            } else if (a.equals("--port") && i + 1 < args.length) {
                port = parsePort(args[++i], port);
                portFlag = true;
            } else if (a.equals("--name") && i + 1 < args.length) {
                name = args[++i];
                nameFlag = true;
            } else {
                positional.add(a);
            }
        }

        if (!hostFlag && positional.size() >= 1) host = positional.get(0);
        if (!portFlag && positional.size() >= 2) port = parsePort(positional.get(1), port);
        if (!nameFlag && positional.size() >= 3) name = positional.get(2);

        return new ClientArgs(host, port, name);
    }

    private static int parsePort(String raw, int fallback) {
        if (raw == null || raw.isEmpty()) return fallback;
        try {
            int p = Integer.parseInt(raw.trim());
            return (p >= 1 && p <= 65535) ? p : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
