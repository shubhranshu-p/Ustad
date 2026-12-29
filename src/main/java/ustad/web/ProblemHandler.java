package ustad.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import ustad.UstadException;

import java.util.Map;

/** Turns problems from any controller into one JSON shape: {"error": "what went wrong"}. */
@RestControllerAdvice
public class ProblemHandler {

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> known(UstadException problem) {
        return ResponseEntity.status(problem.status()).body(Map.of("error", problem.getMessage()));
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> tooBig(MaxUploadSizeExceededException problem) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(
                        Map.of(
                                "error",
                                "That video is too big. It can be up to 60 MB."));
    }
}
