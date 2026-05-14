package com.techton.emailprocessjob.MailProcessServices;

import com.techton.emailprocessjob.enums.SourceType;
import com.techton.emailprocessjob.interfaces.ValidationStrategy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class CorpValidationStrategy implements ValidationStrategy {
    @Override
    public boolean supports(SourceType sourceType) {
        return sourceType == SourceType.CORP;
    }

    @Override
    public Map<String, Boolean> validateBulk(List<String> mailboxMessageIds) {
        // PoC: Graph API'nin "Batch Request" özelliği ile bu 50 mailin body/cc'sini
        // TEK bir HTTP çağrısı ile alıp kuralları işletirsiniz.
        System.out.println("Validating " + mailboxMessageIds.size() + " CORP emails in BULK...");

        // Simülasyon: Hepsini geçerli sayalım
        return mailboxMessageIds.stream()
                .collect(Collectors.toMap(id -> id, id -> true));
    }
}
