package com.techton.emailprocessjob.entities;

import com.techton.emailprocessjob.enums.UploadStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;

@Entity
@Table(name = "email_attachment")
@Data
@NoArgsConstructor
public class EmailAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "email_inbox_id")
    private EmailInbox emailInbox;

    @Column(name = "mailbox_attachment_id", nullable = false)
    private String mailboxAttachmentId;

    private String fileName;

    private String dmsDocumentId;

    @Enumerated(EnumType.STRING)
    private UploadStatus uploadStatus = UploadStatus.PENDING;

    private int retryCount = 0;
}
