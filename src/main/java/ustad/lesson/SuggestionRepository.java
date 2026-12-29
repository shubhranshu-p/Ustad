package ustad.lesson;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SuggestionRepository extends JpaRepository<Suggestion, Long> {

    List<Suggestion> findByVideoIdAndLanguageOrderById(String videoId, String language);

    List<Suggestion> findByVideoId(String videoId);
}
