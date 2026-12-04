package com.pnc.masters.revchange.api;

public class RevChangeNotFoundException extends RuntimeException {

    public RevChangeNotFoundException(Long id) {
        super("Rev change request " + id + " was not found");
    }
}
