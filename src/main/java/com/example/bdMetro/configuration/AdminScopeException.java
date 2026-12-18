package com.example.bdMetro.configuration;

public class AdminScopeException extends RuntimeException {

    public AdminScopeException() {
        super("Solo podés gestionar datos de tu país");
    }
}
