package com.example.sampleapplication.exception;

public class InvalidUuidException extends RuntimeException {

    public InvalidUuidException(String message) {
        super(message);
    }
}
