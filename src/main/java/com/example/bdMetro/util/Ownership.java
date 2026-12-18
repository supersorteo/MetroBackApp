package com.example.bdMetro.util;

public final class Ownership {

    private Ownership() {
    }

    public static boolean isOwner(String callerCode, String ownerCode) {
        return callerCode != null && !callerCode.isBlank() && ownerCode != null
                && callerCode.trim().equalsIgnoreCase(ownerCode.trim());
    }
}
