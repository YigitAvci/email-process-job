package com.techton.emailprocessjob.interfaces;

import com.techton.emailprocessjob.enums.SourceType;

import java.util.List;
import java.util.Map;

public interface ValidationStrategy {
    boolean supports(SourceType sourceType);
    // Tekil validate yerine, ID listesi alıp Map<MailId, Boolean(Geçerli mi?)> dönen yapı
    Map<String, Boolean> validateBulk(List<String> mailboxMessageIds);
}
