package ustad;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts Ustad. It needs SARVAM_API_KEY and a MySQL database: see the README. */
@SpringBootApplication
public class UstadApplication {

    public static void main(String[] args) {
        SpringApplication.run(UstadApplication.class, args);
    }
}
