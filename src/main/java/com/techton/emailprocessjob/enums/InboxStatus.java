package com.techton.emailprocessjob.enums;

public enum InboxStatus {
    NEW,
    VALIDATION_FAILED,
    VALIDATED,
    WORKFLOW_TRIGGERED,
    WORKFLOW_TRIGGERED_PARTIAL,
    NO_DOCUMENTS_UPLOADED, // İş kuralı: Hiçbir belge DMS'e geçemedi
    WORKFLOW_API_FAILED,   // Sistem hatası: Belgeler hazır ama Workflow API çöktü
    SOURCE_NOT_FOUND,
    COMPLETED
}
