package ustad.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import ustad.UstadException;

import java.time.LocalDate;

/**
 * The most Sarvam calls that all visitors together can use in one day. It protects the credits.
 * DAILY_LIMIT=0 switches the live features off, and the demo page keeps working.
 */
@Component
public class Budget {

    private final int limit;
    private LocalDate day = LocalDate.now();
    private int used;

    public Budget(@Value("${ustad.daily-limit}") int limit) {
        this.limit = limit;
    }

    public synchronized void useOne() {
        LocalDate today = LocalDate.now();
        if (!today.equals(day)) {
            day = today;
            used = 0;
        }
        if (used >= limit) {
            throw new UstadException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Ustad has used up its Sarvam credits for today. The demo still works.");
        }
        used++;
    }
}
