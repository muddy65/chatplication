package com.chatplication.common;

/** Shared protocol constants used by both the server and the clients. */
public final class Protocol {

    private Protocol() {}

    public static final int DEFAULT_PORT = 5050;

    /** Default endpoint baked into the client (Railway deployment). */
    public static final String CLIENT_DEFAULT_HOST = "metro.proxy.rlwy.net";
    public static final int CLIENT_DEFAULT_PORT = 47821;

    // Client -> server
    public static final String CMD_HELLO = "HELLO";
    public static final String CMD_LIST = "LIST";
    public static final String CMD_TO = "TO";
    public static final String CMD_QUIT = "QUIT";

    // Server -> client
    public static final String RES_WELCOME = "WELCOME";
    public static final String RES_USERLIST = "USERLIST";
    public static final String RES_FROM = "FROM";
    public static final String RES_SENT = "SENT";
    public static final String RES_ERROR = "ERROR";
}
