package ustad.lesson;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuestionRepository extends JpaRepository<Question, String> {

    Optional<Question> findByIdAndShareKey(String id, String shareKey);

    /** All questions that the video could not answer, oldest first. */
    List<Question> findByShareKeyAndFlaggedTrueOrderByAskedAt(String shareKey);

    List<Question> findByShareKey(String shareKey);
}
