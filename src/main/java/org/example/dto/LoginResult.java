package org.example.dto;

import org.example.dto.response.AccountRecord;

public record LoginResult(AccessToken token, AccountRecord user) {
    @Override public String toString() { return "LoginResult[REDACTED]"; }
}
