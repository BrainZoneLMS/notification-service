package com.lms.notification.repository;

import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EmailLogRepository extends JpaRepository<EmailLog, UUID> {

    List<EmailLog> findByStatusAndRetryCountLessThan(EmailStatus status, int maxRetries);

    Optional<EmailLog> findByEventId(UUID eventId);
}
