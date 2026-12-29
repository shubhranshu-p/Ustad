package ustad;

import org.springframework.http.HttpStatus;

/** A problem we can explain to the user. The status is the HTTP code sent to the browser. */
public class UstadException extends RuntimeException {

    private final HttpStatus status;

    public UstadException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
