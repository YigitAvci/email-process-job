package com.techton.emailprocessjob.adapters;

import com.techton.emailprocessjob.enums.SourceType;

import java.io.InputStream;
import java.util.List;

public interface GraphApiAdapter {
    List<String> discoverNewEmails(SourceType sourceType);
    List<String> getAttachmentIds(String mailboxMessageId);
    InputStream getAttachmentStream(String mailboxMessageId, String attachmentId);
    void moveEmailToProcessing(String mailboxMessageId);
    void moveEmailToCompleted(String mailboxMessageId);
    // Sadece okunmamışları ve belirtilen limit kadar çeker
    List<String> discoverUnreadEmails(SourceType sourceType, int limit);
    // İşlenen mailleri tek seferde (bulk) "Okundu" işaretler ve taşıma işlemi yapar
    void markEmailsAsReadAndProcessing(List<String> mailboxMessageIds);
}


