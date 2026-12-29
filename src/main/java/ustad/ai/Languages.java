package ustad.ai;

import org.springframework.http.HttpStatus;

import ustad.UstadException;

import java.util.LinkedHashMap;
import java.util.Map;

/** Ten Indian languages and English. Sarvam can hear, translate and speak all of them. */
public final class Languages {

    public static final Map<String, String> NAMES = new LinkedHashMap<>();

    static {
        NAMES.put("hi-IN", "Hindi");
        NAMES.put("bn-IN", "Bengali");
        NAMES.put("gu-IN", "Gujarati");
        NAMES.put("kn-IN", "Kannada");
        NAMES.put("ml-IN", "Malayalam");
        NAMES.put("mr-IN", "Marathi");
        NAMES.put("od-IN", "Odia");
        NAMES.put("pa-IN", "Punjabi");
        NAMES.put("ta-IN", "Tamil");
        NAMES.put("te-IN", "Telugu");
        NAMES.put("en-IN", "English");
    }

    private Languages() {}

    public static void check(String languageCode) {
        if (!NAMES.containsKey(languageCode)) {
            throw new UstadException(
                    HttpStatus.BAD_REQUEST, "Please choose one of the listed languages.");
        }
    }
}
