package com.assessment.txn.exception;

import java.io.IOException;

public class PayloadTooLargeException extends IOException {
    public PayloadTooLargeException() { super("request body too large"); }
}
