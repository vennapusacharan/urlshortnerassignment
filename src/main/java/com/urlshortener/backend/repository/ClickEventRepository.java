package com.urlshortener.backend.repository;
import com.urlshortener.backend.entity.ClickEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    List<ClickEvent> findByShortUrlIdOrderByClickedAtDesc(Long shortUrlId, Pageable pageable);
    long countByShortUrlId(Long shortUrlId);
}
