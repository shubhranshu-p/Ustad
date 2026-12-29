package ustad.lesson;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Spring writes the SQL for these from their names. */
public interface VoiceRepository extends JpaRepository<Voice, Long> {

    Optional<Voice> findByVideoIdAndLanguage(String videoId, String language);

    List<Voice> findByVideoId(String videoId);
}
