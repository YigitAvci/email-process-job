package com.techton.emailprocessjob.entities;

import com.techton.emailprocessjob.enums.InboxStatus;
import com.techton.emailprocessjob.enums.SourceType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "email_inbox")
@Data
@NoArgsConstructor
public class EmailInbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mailbox_message_id", unique = true, nullable = false)
    private String mailboxMessageId;

    @Enumerated(EnumType.STRING)
    private SourceType sourceType;

    @Enumerated(EnumType.STRING)
    private InboxStatus status = InboxStatus.NEW;

    private boolean notificationSent = false;

    @OneToMany(mappedBy = "emailInbox", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<EmailAttachment> attachments = new ArrayList<>();
}
