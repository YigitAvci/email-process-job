package com.techton.emailprocessjob.jobs;

import com.techton.emailprocessjob.adapters.DmsAdapter;
import com.techton.emailprocessjob.adapters.GraphApiAdapter;
import com.techton.emailprocessjob.adapters.WorkflowAdapter;
import com.techton.emailprocessjob.entities.EmailAttachment;
import com.techton.emailprocessjob.entities.EmailInbox;
import com.techton.emailprocessjob.enums.InboxStatus;
import com.techton.emailprocessjob.enums.SourceType;
import com.techton.emailprocessjob.enums.UploadStatus;
import com.techton.emailprocessjob.interfaces.ValidationStrategy;
import com.techton.emailprocessjob.repositories.EmailAttachmentRepository;
import com.techton.emailprocessjob.repositories.EmailInboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmailProcessingJobs {

    private final EmailInboxRepository inboxRepository;
    private final EmailAttachmentRepository attachmentRepository;
    private final Map<SourceType, ValidationStrategy> strategyMap;
    private final GraphApiAdapter graphApiAdapter;
    private final DmsAdapter dmsAdapter;
    private final WorkflowAdapter workflowAdapter;

    // 1. DISCOVERY JOB (Optimize Edilmiş High-Performance Versiyon)
    @Scheduled(fixedDelay = 60000) // 1dk
    @SchedulerLock(name = "MailDiscoveryJob_Lock", lockAtLeastFor = "30s", lockAtMostFor = "2m")
    @Transactional
    public void discoverMails() {

        // Sistemin bir seferde yutacağı maksimum mail sayısı (Örn: Her kaynak için 50)
        final int BATCH_SIZE = 50;

        for (SourceType sourceType : SourceType.values()) {

            // 1. Graph API'den SADECE okunmamışları ve limitli çek
            List<String> fetchedMailIds = graphApiAdapter.discoverUnreadEmails(sourceType, BATCH_SIZE);

            if (fetchedMailIds.isEmpty()) {
                continue; // Bu kaynakta yeni mail yoksa diğerine geç
            }

            // 2. BULK IDEMPOTENCY KONTROLÜ (Tek sorguda DB'de var olanları bul)
            List<String> existingIds = inboxRepository.findExistingMailboxMessageIds(fetchedMailIds);

            // DB'de zaten var olanları listeden çıkar (Geriye sadece işlenecekler kalır)
            List<String> mailIdsToProcess = fetchedMailIds.stream()
                    .filter(id -> !existingIds.contains(id))
                    .collect(Collectors.toList());

            if (mailIdsToProcess.isEmpty()) {
                continue;
            }

            // 3. HAFIZADA (Memory) OBJELERİ OLUŞTUR (Döngüde DB'ye gitmek YASAK)
            List<EmailInbox> inboxesToSave = new ArrayList<>();

            for (String mailId : mailIdsToProcess) {
                EmailInbox inbox = new EmailInbox();
                inbox.setMailboxMessageId(mailId);
                inbox.setSourceType(sourceType);
                inbox.setStatus(InboxStatus.NEW);

                // Attachment referanslarını çek ve objeye bağla
                List<String> attIds = graphApiAdapter.getAttachmentIds(mailId);

                attIds.forEach(attId -> {
                    EmailAttachment att = new EmailAttachment();
                    att.setEmailInbox(inbox);
                    att.setMailboxAttachmentId(attId);

                    // Cascade.ALL sayesinde attachmentRepository.save() dememize gerek kalmaz
                    inbox.getAttachments().add(att);
                });

                inboxesToSave.add(inbox);
            }

            // 4. BULK INSERT (Tüm mailleri ve onlara bağlı yüzlerce attachment'ı tek seferde kaydet)
            inboxRepository.saveAll(inboxesToSave);

            // 5. BULK GRAPH API UPDATE (İşlenenlerin hepsini tek bir API call ile 'Okundu' yap)
            graphApiAdapter.markEmailsAsReadAndProcessing(mailIdsToProcess);
        }
    }

    // 2. VALIDATION JOB (Optimize Edilmiş High-Performance Versiyon)
    @Scheduled(fixedDelay = 60000)
    @SchedulerLock(name = "ValidationJob_Lock", lockAtLeastFor = "30s", lockAtMostFor = "2m")
    @Transactional
    public void validateMails() {
        // 1. OOM Koruması: Sadece 100 kaydı çek (Batch Processing)
        Pageable limit = PageRequest.of(0, 100);
        List<EmailInbox> newMails = inboxRepository.findByStatus(InboxStatus.NEW, limit);

        if (newMails.isEmpty()) {
            return;
        }

        // 2. Network Optimizasyonu: Mailleri SourceType'larına göre grupla
        // Örn: CORP olanları bir listeye, PRIV olanları bir listeye ayır.
        Map<SourceType, List<EmailInbox>> groupedMails = newMails.stream()
                .collect(Collectors.groupingBy(EmailInbox::getSourceType));

        // 3. Stratejileri Toplu (Bulk) Olarak Çalıştır
        for (Map.Entry<SourceType, List<EmailInbox>> entry : groupedMails.entrySet()) {
            SourceType type = entry.getKey();
            List<EmailInbox> mailsToValidate = entry.getValue();

            ValidationStrategy strategy = strategyMap.get(type);
            if (strategy == null) {
                throw new RuntimeException("Strategy not found for type: " + type);
            }

            // Sadece ID'leri çıkarıp stratejiye gönder
            List<String> mailIds = mailsToValidate.stream()
                    .map(EmailInbox::getMailboxMessageId)
                    .collect(Collectors.toList());

            // Graph API'ye tek bir bulk request atılır!
            Map<String, Boolean> validationResults = strategy.validateBulk(mailIds);

            // 4. Sonuçları Bellekteki (RAM) Objelerle Eşleştir
            for (EmailInbox mail : mailsToValidate) {
                boolean isValid = validationResults.getOrDefault(mail.getMailboxMessageId(), false);
                mail.setStatus(isValid ? InboxStatus.VALIDATED : InboxStatus.VALIDATION_FAILED);
            }
        }

        // 5. Database Optimizasyonu: Tek tek update atmak yerine BULK UPDATE yap
        inboxRepository.saveAll(newMails);
    }

    // 3. DMS UPLOAD (STREAMING) JOB - Yüksek Performanslı Versiyon
    @Scheduled(fixedDelay = 120000) // 2dk
    @SchedulerLock(name = "DmsUploadJob_Lock", lockAtLeastFor = "1m", lockAtMostFor = "5m")
    // DİKKAT: @Transactional BURADAN KALDIRILDI! Network I/O sırasında DB Connection tutmuyoruz.
    public void uploadToDms() {

        // 1. LIMIT: Sadece 20 döküman al (Sistemin RAM'ine ve bant genişliğine göre ayarlanabilir)
        Pageable limit = PageRequest.of(0, 20);
        List<EmailAttachment> pendingAttachments = attachmentRepository
                .findPendingAttachmentsForValidatedMails(InboxStatus.VALIDATED, UploadStatus.PENDING, limit);

        if (pendingAttachments.isEmpty()) {
            return;
        }

        // 2. CONCURRENCY: Dosyaları sırayla değil, paralel olarak stream et.
        // I/O yoğun bir işlem olduğu için Thread Pool kullanarak hızı katlıyoruz.
        // Not: Java 21 kullanıyorsanız burası Virtual Threads ile kusursuz olur.
        pendingAttachments.parallelStream().forEach(att -> {
            try {
                // Graph API'den oku -> DMS'e yaz (Stream Piping)
                InputStream stream = graphApiAdapter.getAttachmentStream(
                        att.getEmailInbox().getMailboxMessageId(),
                        att.getMailboxAttachmentId()
                );

                String docId = dmsAdapter.uploadDocumentStream(att.getFileName(), stream);

                att.setDmsDocumentId(docId);
                att.setUploadStatus(UploadStatus.SUCCESS);

            } catch (Exception e) {
                // Log the exception details here
                att.setRetryCount(att.getRetryCount() + 1);
                if (att.getRetryCount() >= 3) {
                    att.setUploadStatus(UploadStatus.FAILED);
                }
            }
        });

        // 3. BULK UPDATE: Tüm statü güncellemelerini tek bir DB sorgusu ile yap.
        // Spring Data JPA bu metodu çalıştırırken kendi küçük transaction'ını açıp kapatır.
        attachmentRepository.saveAll(pendingAttachments);
    }

    // 4. WORKFLOW ORCHESTRATOR JOB
    @Scheduled(fixedDelay = 60000)
    @SchedulerLock(name = "WorkflowJob_Lock", lockAtLeastFor = "30s", lockAtMostFor = "2m")
    // DİKKAT: @Transactional kaldırıldı! Network çağrısı sırasında DB connection'ı rehin almayız.
    public void triggerWorkflows() {

        Pageable limit = PageRequest.of(0, 20);
        // Not: Entity'nizde attachments listesi FetchType.EAGER olduğu için
        // Transaction dışında olsak bile veriler RAM'e dolu gelecektir.
        List<EmailInbox> validatedMails = inboxRepository.findByStatus(InboxStatus.VALIDATED, limit);

        if (validatedMails.isEmpty()) {
            return;
        }

        List<EmailInbox> mailsToUpdate = new ArrayList<>();

        for (EmailInbox mail : validatedMails) {
            List<EmailAttachment> attachments = mail.getAttachments();

            // 1. Hala işlenen/bekleyen döküman varsa bu maili geç
            boolean hasPending = attachments.stream()
                    .anyMatch(a -> a.getUploadStatus() == UploadStatus.PENDING);
            if (hasPending) continue;

            // 2. Dökümanları Başarılı ve Başarısız olarak grupla
            List<EmailAttachment> successfulDocs = attachments.stream()
                    .filter(a -> a.getUploadStatus() == UploadStatus.SUCCESS)
                    .toList();

            List<EmailAttachment> failedDocs = attachments.stream()
                    .filter(a -> a.getUploadStatus() == UploadStatus.FAILED)
                    .toList();

            String logPrefix = "[MailID: " + mail.getMailboxMessageId() + "]";

            // 3. Karar Ağacı
            if (successfulDocs.isEmpty()) {
                // DURUM A: İş Kuralı Hatası (Hiç döküman yok)
                log.warn("{} Hiçbir döküman ({} adet) DMS'e yüklenemediği için Workflow BAŞLATILMADI.",
                        logPrefix, failedDocs.size());

                mail.setStatus(InboxStatus.NO_DOCUMENTS_UPLOADED);

            } else {
                try {
                    // Workflow API Çağrısı (Sadece başarılı olanların referans ID'leri ile)
                    List<String> dmsDocumentIds = successfulDocs.stream()
                            .map(EmailAttachment::getDmsDocumentId)
                            .collect(Collectors.toList());

                    workflowAdapter.triggerWorkflow(mail.getId(), dmsDocumentIds);

                    // Workflow API hata vermedi, iş başladı. Şimdi kısmi mi/tam mı kontrolü:
                    if (!failedDocs.isEmpty()) {
                        // DURUM B: Kısmi Başarı
                        List<String> failedFileNames = failedDocs.stream()
                                .map(EmailAttachment::getFileName)
                                .collect(Collectors.toList());

                        log.warn("{} Workflow KISMİ başlatıldı. Manuel yüklenmesi gereken eksik belgeler var: {}",
                                logPrefix, failedFileNames);

                        mail.setStatus(InboxStatus.WORKFLOW_TRIGGERED_PARTIAL);
                    } else {
                        // DURUM C: Tam Başarı
                        log.info("{} Workflow tüm belgelerle ({}) sorunsuz başlatıldı.",
                                logPrefix, successfulDocs.size());

                        mail.setStatus(InboxStatus.WORKFLOW_TRIGGERED);
                    }

                } catch (Exception e) {
                    // DURUM D: Sistem/Entegrasyon Hatası
                    log.error("{} Belgeler hazır olmasına rağmen Workflow API hata fırlattı! İş başlatılamadı. Hata: {}",
                            logPrefix, e.getMessage());

                    mail.setStatus(InboxStatus.WORKFLOW_API_FAILED);
                }
            }

            // Güncellenecekler listesine ekle
            mailsToUpdate.add(mail);
        }

        // 4. Toplu (Bulk) DB Güncellemesi
        if (!mailsToUpdate.isEmpty()) {
            inboxRepository.saveAll(mailsToUpdate);
        }
    }

    private List<String> extractDmsIds(List<EmailAttachment> attachments) {
        return attachments.stream()
                .filter(a -> a.getUploadStatus() == UploadStatus.SUCCESS)
                .map(EmailAttachment::getDmsDocumentId)
                .collect(Collectors.toList());
    }
}
