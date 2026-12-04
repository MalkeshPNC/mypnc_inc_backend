package com.pnc.masters.revchange.api;

public class RevChangeForbiddenException extends RuntimeException {

    public RevChangeForbiddenException() {
        super("Super admin access is required.");
    }
}
