package com.evefarm.esi;

import com.evefarm.util.WebService;

public final class EsiException extends RuntimeException {

    private final int statusCode;

    public EsiException(int statusCode, String answer) {
        super("ESI answered HTTP " + statusCode + WebService.reason(answer));
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }

    public boolean isLoginProblem() {
        return statusCode == 401 || statusCode == 403;
    }

    public boolean isNothingThere() {
        return statusCode == 400 || statusCode == 404 || statusCode == 422;
    }

    public boolean isServerDown() {
        return statusCode >= 502 && statusCode <= 504;
    }

    public boolean isLimit() {
        return statusCode == 420 || statusCode == 429;
    }
}
