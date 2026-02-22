package com.docconvert.service;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.ConversionHistory;
import com.docconvert.entity.ConversionQueue;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.repository.ConversionHistoryRepository;
import com.docconvert.repository.ConversionQueueRepository;
import com.docconvert.repository.UserFileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BatchService {

    private final ConversionService conversionService;
    private final PdfOperationsService pdfOperationsService;
    private final ImageOperationsService imageOperationsService;
    private final FileStorageService fileStorageService;
    private final ConversionQueueRepository queueRepository;
    private final ConversionHistoryRepository historyRepository;
    private final UserFileRepository fileRepository;
    private final NotificationService notificationService;
    private final WebhookService webhookService;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_BATCH_SIZE = 50;

    // ==================== BATCH CONVERSION ====================

    @Transactional
    public BatchConversionResponse startBatchConversion(User user, BatchConversionRequest request) {
        if (request.getFileIds() == null || request.getFileIds().isEmpty()) {
            throw new RuntimeException("No files provided for batch conversion");
        }

        if (request.getFileIds().size() > MAX_BATCH_SIZE) {
            throw new RuntimeException("Maximum batch size is " + MAX_BATCH_SIZE + " files");
        }

        String batchId = UUID.randomUUID().toString();
        List<ConversionResponse> results = new ArrayList<>();

        // Create queue entries for each file
        int index = 0;
        for (Long fileId : request.getFileIds()) {
            UserFile file = fileRepository.findById(fileId)
                    .orElseThrow(() -> new RuntimeException("File not found: " + fileId));

            if (!file.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied to file: " + fileId);
            }

            String optionsJson = null;
            if (request.getOptions() != null) {
                try {
                    optionsJson = objectMapper.writeValueAsString(request.getOptions());
                } catch (Exception e) {
                    log.warn("Could not serialize options: {}", e.getMessage());
                }
            }

            ConversionQueue queueEntry = ConversionQueue.builder()
                    .user(user)
                    .sourceFile(file)
                    .conversionType(request.getConversionType())
                    .optionsJson(optionsJson)
                    .status(ConversionQueue.QueueStatus.PENDING)
                    .priority(5)
                    .batchId(batchId)
                    .build();

            queueRepository.save(queueEntry);
            index++;
        }

        // Process batch asynchronously
        processBatchAsync(batchId, user);

        return BatchConversionResponse.builder()
                .batchId(batchId)
                .totalFiles(request.getFileIds().size())
                .completedFiles(0)
                .failedFiles(0)
                .status("PROCESSING")
                .results(results)
                .startedAt(LocalDateTime.now().format(FORMATTER))
                .build();
    }

    @Async("conversionExecutor")
    public void processBatchAsync(String batchId, User user) {
        List<ConversionQueue> queueEntries = queueRepository.findByBatchIdOrderByCreatedAtAsc(batchId);

        int completedCount = 0;
        int failedCount = 0;
        List<ConversionResponse> results = new ArrayList<>();

        for (ConversionQueue entry : queueEntries) {
            try {
                // Update status to processing
                queueRepository.updateStatusToProcessing(entry.getId(),
                        ConversionQueue.QueueStatus.PROCESSING, LocalDateTime.now());

                // Send progress update
                sendProgressUpdate(user.getUsername(), batchId, completedCount, failedCount, queueEntries.size());

                // Process conversion
                ConversionResponse result = processConversion(entry);
                results.add(result);

                // Update status to completed
                queueRepository.updateStatusToCompleted(entry.getId(),
                        ConversionQueue.QueueStatus.COMPLETED, LocalDateTime.now());

                completedCount++;

            } catch (Exception e) {
                log.error("Batch conversion failed for file {}: {}",
                        entry.getSourceFile().getOriginalName(), e.getMessage());

                queueRepository.updateStatusToFailed(entry.getId(), e.getMessage());
                failedCount++;

                results.add(ConversionResponse.builder()
                        .sourceFileName(entry.getSourceFile().getOriginalName())
                        .status("FAILED")
                        .errorMessage(e.getMessage())
                        .build());
            }
        }

        // Send final update
        sendProgressUpdate(user.getUsername(), batchId, completedCount, failedCount, queueEntries.size());

        // Send notification
        notificationService.notifyBatchComplete(user, batchId, completedCount, queueEntries.size());

        // Trigger webhook
        webhookService.triggerWebhook(user, "batch.completed", Map.of(
                "batchId", batchId,
                "totalFiles", queueEntries.size(),
                "completedFiles", completedCount,
                "failedFiles", failedCount
        ));
    }

    private ConversionResponse processConversion(ConversionQueue entry) throws Exception {
        UserFile sourceFile = entry.getSourceFile();
        User user = entry.getUser();
        String conversionType = entry.getConversionType();

        // Parse options
        Map<String, Object> options = new HashMap<>();
        if (entry.getOptionsJson() != null) {
            try {
                options = objectMapper.readValue(entry.getOptionsJson(), Map.class);
            } catch (Exception e) {
                log.warn("Could not parse options: {}", e.getMessage());
            }
        }

        return switch (conversionType.toUpperCase()) {
            case "WORD_TO_PDF" -> conversionService.wordToPdf(sourceFile, user);
            case "PDF_TO_WORD" -> conversionService.pdfToWord(sourceFile, user);
            case "COMPRESS_PDF" -> {
                String level = options.getOrDefault("level", "medium").toString();
                yield conversionService.compressPdf(sourceFile, user, level);
            }
            case "EXCEL_TO_PDF" -> conversionService.excelToPdf(sourceFile, user);
            case "PPT_TO_PDF" -> conversionService.pptToPdf(sourceFile, user);
            case "PDF_TO_JPG" -> conversionService.pdfToJpg(sourceFile, user);
            case "IMAGE_COMPRESS" -> {
                com.docconvert.dto.ImageOperationDTOs.ImageCompressRequest req =
                        com.docconvert.dto.ImageOperationDTOs.ImageCompressRequest.builder()
                                .quality(options.containsKey("quality") ?
                                        Integer.parseInt(options.get("quality").toString()) : 80)
                                .build();
                yield imageOperationsService.compressImage(sourceFile, user, req);
            }
            default -> throw new RuntimeException("Unsupported conversion type: " + conversionType);
        };
    }

    private void sendProgressUpdate(String username, String batchId, int completed, int failed, int total) {
        Map<String, Object> progress = Map.of(
                "batchId", batchId,
                "completedFiles", completed,
                "failedFiles", failed,
                "totalFiles", total,
                "progress", (int) ((completed + failed) * 100.0 / total)
        );

        messagingTemplate.convertAndSendToUser(username, "/queue/batch-progress", progress);
    }

    // ==================== BATCH STATUS ====================

    public BatchConversionResponse getBatchStatus(String batchId, User user) {
        List<ConversionQueue> entries = queueRepository.findByBatchIdOrderByCreatedAtAsc(batchId);

        if (entries.isEmpty()) {
            throw new RuntimeException("Batch not found: " + batchId);
        }

        // Verify ownership
        if (!entries.get(0).getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        int completed = 0;
        int failed = 0;
        int processing = 0;
        int pending = 0;

        for (ConversionQueue entry : entries) {
            switch (entry.getStatus()) {
                case COMPLETED -> completed++;
                case FAILED -> failed++;
                case PROCESSING -> processing++;
                case PENDING, SCHEDULED -> pending++;
            }
        }

        String status;
        if (pending > 0 || processing > 0) {
            status = "PROCESSING";
        } else if (failed == entries.size()) {
            status = "FAILED";
        } else {
            status = "COMPLETED";
        }

        return BatchConversionResponse.builder()
                .batchId(batchId)
                .totalFiles(entries.size())
                .completedFiles(completed)
                .failedFiles(failed)
                .status(status)
                .startedAt(entries.get(0).getCreatedAt().format(FORMATTER))
                .completedAt(status.equals("COMPLETED") || status.equals("FAILED") ?
                        LocalDateTime.now().format(FORMATTER) : null)
                .build();
    }

    // ==================== CANCEL BATCH ====================

    @Transactional
    public void cancelBatch(String batchId, User user) {
        List<ConversionQueue> entries = queueRepository.findByBatchIdOrderByCreatedAtAsc(batchId);

        if (entries.isEmpty()) {
            throw new RuntimeException("Batch not found: " + batchId);
        }

        if (!entries.get(0).getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        for (ConversionQueue entry : entries) {
            if (entry.getStatus() == ConversionQueue.QueueStatus.PENDING ||
                    entry.getStatus() == ConversionQueue.QueueStatus.SCHEDULED) {
                entry.setStatus(ConversionQueue.QueueStatus.CANCELLED);
                queueRepository.save(entry);
            }
        }
    }

    // ==================== QUEUE MANAGEMENT ====================

    public List<Map<String, Object>> getQueuedTasks(User user) {
        List<ConversionQueue> entries = queueRepository.findByUserIdOrderByCreatedAtDesc(user.getId());

        return entries.stream().map(entry -> {
            Map<String, Object> task = new HashMap<>();
            task.put("id", entry.getId());
            task.put("fileName", entry.getSourceFile().getOriginalName());
            task.put("conversionType", entry.getConversionType());
            task.put("status", entry.getStatus().name());
            task.put("batchId", entry.getBatchId());
            task.put("createdAt", entry.getCreatedAt().format(FORMATTER));
            task.put("scheduledAt", entry.getScheduledAt() != null ?
                    entry.getScheduledAt().format(FORMATTER) : null);
            return task;
        }).collect(Collectors.toList());
    }

    @Transactional
    public void cancelQueuedTask(Long taskId, User user) {
        ConversionQueue entry = queueRepository.findById(taskId)
                .orElseThrow(() -> new RuntimeException("Task not found"));

        if (!entry.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (entry.getStatus() == ConversionQueue.QueueStatus.PROCESSING) {
            throw new RuntimeException("Cannot cancel a task that is currently processing");
        }

        entry.setStatus(ConversionQueue.QueueStatus.CANCELLED);
        queueRepository.save(entry);
    }

    // ==================== SCHEDULED CONVERSION ====================

    @Transactional
    public Map<String, Object> scheduleConversion(User user, Long fileId, String conversionType,
                                                  LocalDateTime scheduledAt, Map<String, Object> options) {
        UserFile file = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!file.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        String optionsJson = null;
        if (options != null) {
            try {
                optionsJson = objectMapper.writeValueAsString(options);
            } catch (Exception e) {
                log.warn("Could not serialize options: {}", e.getMessage());
            }
        }

        ConversionQueue entry = ConversionQueue.builder()
                .user(user)
                .sourceFile(file)
                .conversionType(conversionType)
                .optionsJson(optionsJson)
                .status(ConversionQueue.QueueStatus.SCHEDULED)
                .scheduledAt(scheduledAt)
                .priority(5)
                .build();

        entry = queueRepository.save(entry);

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", entry.getId());
        result.put("fileName", file.getOriginalName());
        result.put("conversionType", conversionType);
        result.put("scheduledAt", scheduledAt.format(FORMATTER));
        result.put("status", "SCHEDULED");

        return result;
    }
}