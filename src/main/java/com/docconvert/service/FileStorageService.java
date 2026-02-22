package com.docconvert.service;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.*;
import com.docconvert.repository.*;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class FileStorageService {

    private final UserFileRepository fileRepository;
    private final FileFolderRepository folderRepository;
    private final FileTagRepository tagRepository;
    private final SharedFileRepository sharedFileRepository;
    private final UserActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;
    private final S3Service s3Service;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${app.upload.dir:./uploads}")
    private String uploadDir;

    @Value("${app.converted.dir:./converted}")
    private String convertedDir;

    @Value("${app.thumbnails.dir:./thumbnails}")
    private String thumbnailsDir;

    @Value("${app.max-storage-per-user:10737418240}")
    private Long maxStoragePerUser;

    private Path uploadPath;
    private Path convertedPath;
    private Path thumbnailsPath;

    public FileStorageService(UserFileRepository fileRepository,
                              FileFolderRepository folderRepository,
                              FileTagRepository tagRepository,
                              SharedFileRepository sharedFileRepository,
                              UserActivityLogRepository activityLogRepository,
                              UserRepository userRepository,
                              S3Service s3Service) {
        this.fileRepository = fileRepository;
        this.folderRepository = folderRepository;
        this.tagRepository = tagRepository;
        this.sharedFileRepository = sharedFileRepository;
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
        this.s3Service = s3Service;
    }

    @PostConstruct
    public void init() {
        try {
            uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            convertedPath = Paths.get(convertedDir).toAbsolutePath().normalize();
            thumbnailsPath = Paths.get(thumbnailsDir).toAbsolutePath().normalize();
            Files.createDirectories(uploadPath);
            Files.createDirectories(convertedPath);
            Files.createDirectories(thumbnailsPath);
            log.info("Storage directories initialized");
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directories", e);
        }
    }

    @Transactional
    public UserFile storeFile(MultipartFile file, User user) throws IOException {
        return storeFile(file, user, null);
    }

    @Transactional
    public UserFile storeFile(MultipartFile file, User user, Long folderId) throws IOException {
        // Check storage limit
        if (!hasStorageSpace(user, file.getSize())) {
            long remaining = getRemainingStorage(user);
            throw new IOException("Storage limit exceeded. You have " + formatFileSize(remaining) +
                    " remaining. Max storage: " + formatFileSize(maxStoragePerUser));
        }

        String originalFileName = StringUtils.cleanPath(Objects.requireNonNull(file.getOriginalFilename()));
        String fileExtension = getFileExtension(originalFileName);
        String uniqueFileName = UUID.randomUUID() + "_" + originalFileName;

        // Calculate checksum
        String checksum = calculateChecksum(file.getInputStream());

        // Check for duplicate file
        Optional<UserFile> existingFile = fileRepository.findByChecksum(checksum);
        if (existingFile.isPresent() && existingFile.get().getUser().getId().equals(user.getId())) {
            log.info("Duplicate file detected: {}", originalFileName);
            // Could return existing file or create a reference
        }

        // Create user-specific directory
        Path userUploadPath = uploadPath.resolve(String.valueOf(user.getId()));
        Files.createDirectories(userUploadPath);

        Path targetLocation = userUploadPath.resolve(uniqueFileName);
        Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

        // Generate thumbnail for images
        String thumbnailPath = null;
        String thumbnailUrl = null;
        if (isImageFile(fileExtension)) {
            try {
                thumbnailPath = generateThumbnail(targetLocation.toString(), user.getId(), uniqueFileName);
                thumbnailUrl = "/api/files/thumbnail/" + uniqueFileName;
            } catch (Exception e) {
                log.warn("Failed to generate thumbnail: {}", e.getMessage());
            }
        }

        // Get image dimensions
        Integer width = null;
        Integer height = null;
        if (isImageFile(fileExtension)) {
            try {
                BufferedImage img = ImageIO.read(targetLocation.toFile());
                if (img != null) {
                    width = img.getWidth();
                    height = img.getHeight();
                }
            } catch (Exception e) {
                log.warn("Failed to get image dimensions: {}", e.getMessage());
            }
        }

        // Upload to S3
        String s3Key = null;
        String s3Url = null;
        try {
            s3Key = s3Service.uploadFile(file, user.getId(), uniqueFileName);
            s3Url = s3Service.getFileUrl(s3Key);
        } catch (Exception e) {
            log.warn("S3 upload failed, using local storage only: {}", e.getMessage());
        }

        // Get folder if specified
        FileFolder folder = null;
        if (folderId != null) {
            folder = folderRepository.findById(folderId)
                    .orElseThrow(() -> new RuntimeException("Folder not found"));
            if (!folder.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied to folder");
            }
        }

        UserFile userFile = UserFile.builder()
                .user(user)
                .folder(folder)
                .fileName(uniqueFileName)
                .originalName(originalFileName)
                .filePath(targetLocation.toString())
                .fileSize(file.getSize())
                .fileType(fileExtension)
                .mimeType(file.getContentType())
                .checksum(checksum)
                .s3Key(s3Key)
                .s3Url(s3Url)
                .thumbnailPath(thumbnailPath)
                .thumbnailUrl(thumbnailUrl)
                .width(width)
                .height(height)
                .isConverted(false)
                .isFavorite(false)
                .isDeleted(false)
                .build();

        userFile = fileRepository.save(userFile);

        // Update user storage
        updateUserStorage(user);

        // Log activity
        logActivity(user, "FILE_UPLOAD", "Uploaded file: " + originalFileName);

        return userFile;
    }

    @Transactional
    public UserFile storeConvertedFile(byte[] fileBytes, String fileName, String mimeType, User user) throws IOException {
        String uniqueFileName = UUID.randomUUID() + "_" + fileName;
        String fileExtension = getFileExtension(fileName);

        // Create user-specific directory
        Path userConvertedPath = convertedPath.resolve(String.valueOf(user.getId()));
        Files.createDirectories(userConvertedPath);

        Path targetLocation = userConvertedPath.resolve(uniqueFileName);
        Files.write(targetLocation, fileBytes);

        // Calculate checksum
        String checksum = DigestUtils.sha256Hex(fileBytes);

        // Upload to S3
        String s3Key = null;
        String s3Url = null;
        try {
            s3Key = s3Service.uploadBytes(fileBytes, user.getId(), uniqueFileName, mimeType);
            s3Url = s3Service.getFileUrl(s3Key);
        } catch (Exception e) {
            log.warn("S3 upload failed for converted file: {}", e.getMessage());
        }

        UserFile userFile = UserFile.builder()
                .user(user)
                .fileName(uniqueFileName)
                .originalName(fileName)
                .filePath(targetLocation.toString())
                .fileSize((long) fileBytes.length)
                .fileType(fileExtension)
                .mimeType(mimeType)
                .checksum(checksum)
                .s3Key(s3Key)
                .s3Url(s3Url)
                .isConverted(true)
                .isFavorite(false)
                .isDeleted(false)
                .build();

        userFile = fileRepository.save(userFile);

        // Update user storage
        updateUserStorage(user);

        return userFile;
    }

    public Resource loadFileAsResource(Long fileId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        // Increment access count
        fileRepository.incrementAccessCount(fileId, LocalDateTime.now());

        try {
            Path filePath = Paths.get(userFile.getFilePath()).normalize();
            Resource resource = new UrlResource(filePath.toUri());

            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new RuntimeException("File not found or not readable");
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException("File not found", e);
        }
    }

    public Resource loadThumbnail(String fileName) {
        try {
            // Search for thumbnail across user directories
            Path thumbnail = Files.walk(thumbnailsPath)
                    .filter(path -> path.getFileName().toString().equals("thumb_" + fileName))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("Thumbnail not found"));

            Resource resource = new UrlResource(thumbnail.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new RuntimeException("Thumbnail not readable");
        } catch (IOException e) {
            throw new RuntimeException("Thumbnail not found", e);
        }
    }

    public List<FileResponse> getUserFiles(User user) {
        return getUserFiles(user, false);
    }

    public List<FileResponse> getUserFiles(User user, boolean includeDeleted) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        List<UserFile> files;

        if (includeDeleted) {
            files = fileRepository.findByUserIdOrderByUploadedAtDesc(user.getId());
        } else {
            files = fileRepository.findByUserIdAndIsDeletedFalseOrderByUploadedAtDesc(user.getId());
        }

        return files.stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());
    }

    public Page<FileResponse> getUserFilesPaged(User user, Pageable pageable) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return fileRepository.findByUserIdAndIsDeletedFalseOrderByUploadedAtDesc(user.getId(), pageable)
                .map(f -> mapToFileResponse(f, formatter));
    }

    public List<FileResponse> getFilesInFolder(User user, Long folderId) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        List<UserFile> files;

        if (folderId == null) {
            files = fileRepository.findByUserIdAndFolderIsNullAndIsDeletedFalse(user.getId());
        } else {
            files = fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
        }

        return files.stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());
    }

    public List<FileResponse> getFavoriteFiles(User user) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return fileRepository.findByUserIdAndIsFavoriteTrueAndIsDeletedFalse(user.getId())
                .stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());
    }

    public List<FileResponse> getRecentFiles(User user, int limit) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return fileRepository.findRecentFiles(user.getId(), PageRequest.of(0, limit))
                .stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());
    }

    public List<FileResponse> getDeletedFiles(User user) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return fileRepository.findByUserIdAndIsDeletedTrue(user.getId())
                .stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());
    }

    public SearchResponse searchFiles(User user, SearchRequest request) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        Pageable pageable = PageRequest.of(
                request.getPage() != null ? request.getPage() : 0,
                request.getSize() != null ? request.getSize() : 20
        );

        Page<UserFile> filePage = fileRepository.searchFiles(user.getId(), request.getQuery(), pageable);

        List<FileResponse> files = filePage.getContent().stream()
                .map(f -> mapToFileResponse(f, formatter))
                .collect(Collectors.toList());

        return SearchResponse.builder()
                .files(files)
                .totalCount(filePage.getTotalElements())
                .totalPages(filePage.getTotalPages())
                .currentPage(filePage.getNumber())
                .build();
    }

    public UserFile getFileById(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("File not found"));
    }

    @Transactional
    public void deleteFile(Long fileId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        // Soft delete
        fileRepository.softDelete(fileId, LocalDateTime.now());
        logActivity(user, "FILE_DELETE", "Moved to trash: " + userFile.getOriginalName());
    }

    @Transactional
    public void permanentlyDeleteFile(Long fileId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        // Delete physical file
        try {
            Files.deleteIfExists(Paths.get(userFile.getFilePath()));
            if (userFile.getThumbnailPath() != null) {
                Files.deleteIfExists(Paths.get(userFile.getThumbnailPath()));
            }
            if (userFile.getS3Key() != null) {
                s3Service.deleteFile(userFile.getS3Key());
            }
        } catch (IOException e) {
            log.warn("Could not delete file from disk: {}", e.getMessage());
        }

        // Delete shared file references
        sharedFileRepository.deleteByFileId(fileId);

        // Update references in other tables
        entityManager.createQuery("UPDATE OcrResult o SET o.sourceFile = null WHERE o.sourceFile.id = :fileId")
                .setParameter("fileId", fileId)
                .executeUpdate();
        entityManager.createQuery("UPDATE ConversionHistory ch SET ch.sourceFile = null WHERE ch.sourceFile.id = :fileId")
                .setParameter("fileId", fileId)
                .executeUpdate();
        entityManager.createQuery("UPDATE ConversionHistory ch SET ch.convertedFile = null WHERE ch.convertedFile.id = :fileId")
                .setParameter("fileId", fileId)
                .executeUpdate();

        fileRepository.delete(userFile);

        // Update user storage
        updateUserStorage(user);

        logActivity(user, "FILE_PERMANENT_DELETE", "Permanently deleted: " + userFile.getOriginalName());
    }

    @Transactional
    public void restoreFile(Long fileId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        fileRepository.restore(fileId);
        logActivity(user, "FILE_RESTORE", "Restored file: " + userFile.getOriginalName());
    }

    @Transactional
    public void emptyTrash(User user) {
        List<UserFile> deletedFiles = fileRepository.findByUserIdAndIsDeletedTrue(user.getId());
        for (UserFile file : deletedFiles) {
            permanentlyDeleteFile(file.getId(), user);
        }
    }

    @Transactional
    public void toggleFavorite(Long fileId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        fileRepository.updateFavorite(fileId, !userFile.getIsFavorite());
    }

    @Transactional
    public void moveToFolder(Long fileId, Long folderId, User user) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (folderId != null) {
            FileFolder folder = folderRepository.findById(folderId)
                    .orElseThrow(() -> new RuntimeException("Folder not found"));
            if (!folder.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied to folder");
            }
        }

        fileRepository.moveToFolder(fileId, folderId);
    }

    // Folder operations
    @Transactional
    public FolderDTO createFolder(User user, CreateFolderRequest request) {
        // Check if folder with same name exists in parent
        if (folderRepository.existsByUserIdAndParentIdAndName(user.getId(), request.getParentId(), request.getName())) {
            throw new RuntimeException("Folder with this name already exists");
        }

        FileFolder parent = null;
        if (request.getParentId() != null) {
            parent = folderRepository.findById(request.getParentId())
                    .orElseThrow(() -> new RuntimeException("Parent folder not found"));
            if (!parent.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied to parent folder");
            }
        }

        FileFolder folder = FileFolder.builder()
                .user(user)
                .parent(parent)
                .name(request.getName())
                .description(request.getDescription())
                .color(request.getColor())
                .icon(request.getIcon())
                .isDeleted(false)
                .build();

        folder = folderRepository.save(folder);
        return mapToFolderDTO(folder);
    }

    public List<FolderDTO> getFolders(User user, Long parentId) {
        List<FileFolder> folders;
        if (parentId == null) {
            folders = folderRepository.findByUserIdAndParentIsNullAndIsDeletedFalseOrderByNameAsc(user.getId());
        } else {
            folders = folderRepository.findByParentIdAndIsDeletedFalseOrderByNameAsc(parentId);
        }
        return folders.stream().map(this::mapToFolderDTO).collect(Collectors.toList());
    }

    @Transactional
    public void deleteFolder(Long folderId, User user) {
        FileFolder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new RuntimeException("Folder not found"));

        if (!folder.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        // Delete all files in folder
        List<UserFile> files = fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
        for (UserFile file : files) {
            deleteFile(file.getId(), user);
        }

        // Delete subfolders recursively
        List<FileFolder> subFolders = folderRepository.findByParentIdAndIsDeletedFalseOrderByNameAsc(folderId);
        for (FileFolder subFolder : subFolders) {
            deleteFolder(subFolder.getId(), user);
        }

        folderRepository.softDelete(folderId, LocalDateTime.now());
    }

    // Tag operations
    @Transactional
    public TagDTO createTag(User user, CreateTagRequest request) {
        if (tagRepository.existsByUserIdAndName(user.getId(), request.getName())) {
            throw new RuntimeException("Tag with this name already exists");
        }

        FileTag tag = FileTag.builder()
                .user(user)
                .name(request.getName())
                .color(request.getColor() != null ? request.getColor() : "#3B82F6")
                .description(request.getDescription())
                .build();

        tag = tagRepository.save(tag);
        return mapToTagDTO(tag);
    }

    public List<TagDTO> getTags(User user) {
        return tagRepository.findByUserIdOrderByNameAsc(user.getId())
                .stream()
                .map(this::mapToTagDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public void addTagToFile(Long fileId, Long tagId, User user) {
        UserFile file = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));
        FileTag tag = tagRepository.findById(tagId)
                .orElseThrow(() -> new RuntimeException("Tag not found"));

        if (!file.getUser().getId().equals(user.getId()) || !tag.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        file.getTags().add(tag);
        fileRepository.save(file);
    }

    @Transactional
    public void removeTagFromFile(Long fileId, Long tagId, User user) {
        UserFile file = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!file.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        file.getTags().removeIf(t -> t.getId().equals(tagId));
        fileRepository.save(file);
    }

    // Sharing
    @Transactional
    public ShareResponse shareFile(Long fileId, User user, ShareRequest request, String baseUrl) {
        UserFile userFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found"));

        if (!userFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        String shareToken = UUID.randomUUID().toString();
        String shareUrl = baseUrl + "/api/share/public/" + shareToken;

        SharedFile sharedFile = SharedFile.builder()
                .file(userFile)
                .user(user)
                .shareToken(shareToken)
                .shareUrl(shareUrl)
                .isActive(true)
                .downloadCount(0)
                .accessCount(0)
                .allowPreview(request.getAllowPreview() != null ? request.getAllowPreview() : true)
                .notifyOnDownload(request.getNotifyOnDownload() != null ? request.getNotifyOnDownload() : false)
                .build();

        if (request.getExpirationHours() != null && request.getExpirationHours() > 0) {
            sharedFile.setExpiresAt(LocalDateTime.now().plusHours(request.getExpirationHours()));
        }

        if (request.getMaxDownloads() != null && request.getMaxDownloads() > 0) {
            sharedFile.setMaxDownloads(request.getMaxDownloads());
        }

        if (request.getPassword() != null && !request.getPassword().isEmpty()) {
            sharedFile.setPasswordHash(DigestUtils.sha256Hex(request.getPassword()));
        }

        sharedFileRepository.save(sharedFile);
        logActivity(user, "FILE_SHARE", "Shared file: " + userFile.getOriginalName());

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return ShareResponse.builder()
                .id(sharedFile.getId())
                .shareToken(shareToken)
                .shareUrl(shareUrl)
                .expiresAt(sharedFile.getExpiresAt() != null ? sharedFile.getExpiresAt().format(formatter) : null)
                .maxDownloads(sharedFile.getMaxDownloads())
                .downloadCount(0)
                .hasPassword(sharedFile.getPasswordHash() != null)
                .allowPreview(sharedFile.getAllowPreview())
                .fileName(userFile.getOriginalName())
                .fileSize(userFile.getFileSize())
                .createdAt(sharedFile.getCreatedAt().format(formatter))
                .build();
    }

    public Resource loadSharedFile(String shareToken, String password) {
        SharedFile sharedFile = sharedFileRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new RuntimeException("Share link not found"));

        validateSharedFile(sharedFile, password);

        sharedFileRepository.incrementDownloadCount(sharedFile.getId());

        return loadFileAsResourceByPath(sharedFile.getFile().getFilePath());
    }

    public FileResponse getSharedFileInfo(String shareToken) {
        SharedFile sharedFile = sharedFileRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new RuntimeException("Share link not found"));

        if (!sharedFile.getIsActive()) {
            throw new RuntimeException("Share link is no longer active");
        }

        if (sharedFile.isExpired()) {
            throw new RuntimeException("Share link has expired");
        }

        sharedFileRepository.incrementAccessCount(sharedFile.getId(), LocalDateTime.now());

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return mapToFileResponse(sharedFile.getFile(), formatter);
    }

    public String getSharedFileName(String shareToken) {
        SharedFile sharedFile = sharedFileRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new RuntimeException("Share link not found"));
        return sharedFile.getFile().getOriginalName();
    }

    public List<ShareResponse> getSharedLinks(User user) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return sharedFileRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(s -> ShareResponse.builder()
                        .id(s.getId())
                        .shareToken(s.getShareToken())
                        .shareUrl(s.getShareUrl())
                        .expiresAt(s.getExpiresAt() != null ? s.getExpiresAt().format(formatter) : null)
                        .maxDownloads(s.getMaxDownloads())
                        .downloadCount(s.getDownloadCount())
                        .hasPassword(s.getPasswordHash() != null)
                        .allowPreview(s.getAllowPreview())
                        .fileName(s.getFile().getOriginalName())
                        .fileSize(s.getFile().getFileSize())
                        .createdAt(s.getCreatedAt().format(formatter))
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public void revokeShareLink(Long shareId, User user) {
        SharedFile sharedFile = sharedFileRepository.findById(shareId)
                .orElseThrow(() -> new RuntimeException("Share link not found"));

        if (!sharedFile.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        sharedFile.setIsActive(false);
        sharedFileRepository.save(sharedFile);
    }

    private void validateSharedFile(SharedFile sharedFile, String password) {
        if (!sharedFile.getIsActive()) {
            throw new RuntimeException("Share link is no longer active");
        }

        if (sharedFile.isExpired()) {
            throw new RuntimeException("Share link has expired");
        }

        if (sharedFile.hasReachedMaxDownloads()) {
            throw new RuntimeException("Maximum download limit reached");
        }

        if (sharedFile.getPasswordHash() != null) {
            if (password == null || !DigestUtils.sha256Hex(password).equals(sharedFile.getPasswordHash())) {
                throw new RuntimeException("Invalid password");
            }
        }
    }

    // Storage management
    public boolean hasStorageSpace(User user, long fileSize) {
        Long currentUsage = fileRepository.getTotalStorageByUserId(user.getId());
        if (currentUsage == null) currentUsage = 0L;
        return (currentUsage + fileSize) <= maxStoragePerUser;
    }

    public long getRemainingStorage(User user) {
        Long currentUsage = fileRepository.getTotalStorageByUserId(user.getId());
        if (currentUsage == null) currentUsage = 0L;
        return maxStoragePerUser - currentUsage;
    }

    public long getMaxStoragePerUser() {
        return maxStoragePerUser;
    }

    @Transactional
    public void updateUserStorage(User user) {
        Long totalStorage = fileRepository.getTotalStorageByUserId(user.getId());
        if (totalStorage == null) totalStorage = 0L;
        userRepository.updateStorageUsed(user.getId(), totalStorage);
    }

    public DashboardStats getDashboardStats(User user) {
        Long totalFiles = fileRepository.countByUserIdAndIsDeletedFalse(user.getId());
        Long totalStorage = fileRepository.getTotalStorageByUserId(user.getId());
        if (totalStorage == null) totalStorage = 0L;

        Long sharedFiles = sharedFileRepository.countByUserIdAndIsActiveTrue(user.getId());

        int usagePercent = (int) ((totalStorage * 100) / maxStoragePerUser);

        // Get files by type
        Map<String, Long> filesByType = new HashMap<>();
        fileRepository.getStorageByFileType(user.getId()).forEach(row -> {
            filesByType.put((String) row[0], (Long) row[1]);
        });

        return DashboardStats.builder()
                .totalFiles(totalFiles)
                .totalStorage(totalStorage)
                .storageLimit(maxStoragePerUser)
                .sharedFiles(sharedFiles)
                .formattedStorage(formatFileSize(totalStorage))
                .formattedStorageLimit(formatFileSize(maxStoragePerUser))
                .storageUsagePercent(usagePercent)
                .filesByType(filesByType)
                .build();
    }

    // Bulk download
    public byte[] createZipArchive(List<Long> fileIds, User user) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            for (Long fileId : fileIds) {
                UserFile file = fileRepository.findById(fileId)
                        .orElseThrow(() -> new RuntimeException("File not found: " + fileId));

                if (!file.getUser().getId().equals(user.getId())) {
                    throw new RuntimeException("Access denied to file: " + fileId);
                }

                java.util.zip.ZipEntry entry = new java.util.zip.ZipEntry(file.getOriginalName());
                zos.putNextEntry(entry);
                Files.copy(Paths.get(file.getFilePath()), zos);
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }

    // Helper methods
    private Resource loadFileAsResourceByPath(String filePath) {
        try {
            Path path = Paths.get(filePath).normalize();
            Resource resource = new UrlResource(path.toUri());

            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new RuntimeException("File not found or not readable");
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException("File not found", e);
        }
    }

    private String generateThumbnail(String sourcePath, Long userId, String fileName) throws IOException {
        Path userThumbnailPath = thumbnailsPath.resolve(String.valueOf(userId));
        Files.createDirectories(userThumbnailPath);

        String thumbnailFileName = "thumb_" + fileName;
        Path thumbnailPath = userThumbnailPath.resolve(thumbnailFileName);

        Thumbnails.of(new File(sourcePath))
                .size(200, 200)
                .keepAspectRatio(true)
                .outputQuality(0.8)
                .toFile(thumbnailPath.toFile());

        return thumbnailPath.toString();
    }

    private String calculateChecksum(InputStream inputStream) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException("Failed to create checksum", e);
        }

        byte[] buffer = new byte[8192];
        int read;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        while ((read = inputStream.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
            baos.write(buffer, 0, read);
        }

        byte[] hash = digest.digest();
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        return hexString.toString();
    }

    private void logActivity(User user, String type, String description) {
        UserActivityLog log = UserActivityLog.builder()
                .user(user)
                .activityType(type)
                .description(description)
                .build();
        activityLogRepository.save(log);
    }

    private FileResponse mapToFileResponse(UserFile f, DateTimeFormatter formatter) {
        List<TagDTO> tags = f.getTags().stream()
                .map(this::mapToTagDTO)
                .collect(Collectors.toList());

        return FileResponse.builder()
                .id(f.getId())
                .fileName(f.getFileName())
                .originalName(f.getOriginalName())
                .fileSize(f.getFileSize())
                .formattedSize(formatFileSize(f.getFileSize()))
                .fileType(f.getFileType())
                .mimeType(f.getMimeType())
                .s3Url(f.getS3Url())
                .thumbnailUrl(f.getThumbnailUrl())
                .isConverted(f.getIsConverted())
                .isFavorite(f.getIsFavorite())
                .isDeleted(f.getIsDeleted())
                .pageCount(f.getPageCount())
                .width(f.getWidth())
                .height(f.getHeight())
                .folderId(f.getFolder() != null ? f.getFolder().getId() : null)
                .folderPath(f.getFolder() != null ? f.getFolder().getPath() : null)
                .tags(tags)
                .uploadedAt(f.getUploadedAt().format(formatter))
                .lastAccessedAt(f.getLastAccessedAt() != null ? f.getLastAccessedAt().format(formatter) : null)
                .accessCount(f.getAccessCount())
                .version(f.getVersion())
                .build();
    }

    private FolderDTO mapToFolderDTO(FileFolder folder) {
        long fileCount = folderRepository.countFilesInFolder(folder.getId());
        long subFolderCount = folderRepository.countSubFolders(folder.getId());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        return FolderDTO.builder()
                .id(folder.getId())
                .name(folder.getName())
                .description(folder.getDescription())
                .color(folder.getColor())
                .icon(folder.getIcon())
                .path(folder.getPath())
                .parentId(folder.getParent() != null ? folder.getParent().getId() : null)
                .fileCount((int) fileCount)
                .subFolderCount((int) subFolderCount)
                .createdAt(folder.getCreatedAt().format(formatter))
                .updatedAt(folder.getUpdatedAt().format(formatter))
                .build();
    }

    private TagDTO mapToTagDTO(FileTag tag) {
        return TagDTO.builder()
                .id(tag.getId())
                .name(tag.getName())
                .color(tag.getColor())
                .description(tag.getDescription())
                .fileCount(tag.getFiles().size())
                .build();
    }

    private String getFileExtension(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        return lastDot > 0 ? fileName.substring(lastDot + 1).toLowerCase() : "";
    }

    private boolean isImageFile(String extension) {
        return Arrays.asList("jpg", "jpeg", "png", "gif", "bmp", "webp", "tiff", "tif").contains(extension.toLowerCase());
    }

    private String formatFileSize(Long bytes) {
        if (bytes == null || bytes == 0) return "0 Bytes";
        String[] sizes = {"Bytes", "KB", "MB", "GB", "TB"};
        int i = (int) Math.floor(Math.log(bytes) / Math.log(1024));
        return String.format("%.2f %s", bytes / Math.pow(1024, i), sizes[i]);
    }
}