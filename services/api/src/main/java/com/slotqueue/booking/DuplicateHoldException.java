package com.slotqueue.booking;

public class DuplicateHoldException extends RuntimeException {
    public DuplicateHoldException(String msg) { super(msg); }
}
