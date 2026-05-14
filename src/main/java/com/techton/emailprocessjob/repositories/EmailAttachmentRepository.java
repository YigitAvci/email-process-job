package com.techton.emailprocessjob.repositories;

import com.techton.emailprocessjob.entities.EmailAttachment;
import com.techton.emailprocessjob.enums.InboxStatus;
import com.techton.emailprocessjob.enums.UploadStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailAttachmentRepository extends JpaRepository<EmailAttachment, Long> {

    // İsterseniz ileride retry mekanizmasında limit altı fail olanları da çekmek için
    // şu şekilde bir sorgu da ekleyebilirsiniz:
    @Query("SELECT a FROM EmailAttachment a WHERE a.emailInbox.status = :inboxStatus AND (a.uploadStatus = 'PENDING' OR (a.uploadStatus = 'FAILED' AND a.retryCount < 3))")
    List<EmailAttachment> findAttachmentsToProcess(
            @Param("inboxStatus") InboxStatus inboxStatus
    );

    // Artık Pageable alıyor, böylece sadece istediğimiz kadarını çekeceğiz
    @Query("SELECT a FROM EmailAttachment a WHERE a.emailInbox.status = :inboxStatus AND a.uploadStatus = :uploadStatus")
    List<EmailAttachment> findPendingAttachmentsForValidatedMails(
            @Param("inboxStatus") InboxStatus inboxStatus,
            @Param("uploadStatus") UploadStatus uploadStatus,
            Pageable pageable
    );
}
