package com.chatplication.common;

/** A registered chat user: display name plus the server-assigned ID. */
public final class User {
    public final String name;
    public final int id;

    public User(String name, int id) {
        this.name = name;
        this.id = id;
    }
}
