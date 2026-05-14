package com.techton.emailprocessjob.repositories;

import com.techton.emailprocessjob.entities.EmailInbox;
import com.techton.emailprocessjob.enums.InboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailInboxRepository extends JpaRepository<EmailInbox, Long> {

    // N+1 sorununu önlemek ve RAM'i korumak için limitli çekim (Pagination)
    List<EmailInbox> findByStatus(InboxStatus status, Pageable pageable);

    // N defa DB'ye gitmek yerine, listeyi verip "hangileri zaten DB'de var" diye tek seferde soruyoruz.
    @Query("SELECT e.mailboxMessageId FROM EmailInbox e WHERE e.mailboxMessageId IN :ids")
    List<String> findExistingMailboxMessageIds(@Param("ids") List<String> ids);
}
