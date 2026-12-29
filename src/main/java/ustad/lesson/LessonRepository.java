package ustad.lesson;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LessonRepository extends JpaRepository<Lesson, String> {

    Optional<Lesson> findFirstByOrderByCreatedAt();

    /** An earlier lesson with the same video, if there is one. */
    Optional<Lesson> findFirstByVideoIdStartingWith(String videoHash);

    boolean existsByVideoId(String videoId);
}
