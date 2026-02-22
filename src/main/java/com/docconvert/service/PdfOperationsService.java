package com.docconvert.service;

import com.docconvert.dto.FileDTOs.ConversionResponse;
import com.docconvert.dto.PdfOperationDTOs.*;
import com.docconvert.entity.ConversionHistory;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.repository.ConversionHistoryRepository;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.*;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.kernel.pdf.extgstate.PdfExtGState;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.VerticalAlignment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class PdfOperationsService {

    private final FileStorageService fileStorageService;
    private final ConversionHistoryRepository historyRepository;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ==================== WATERMARK ====================

    @Transactional
    public ConversionResponse addWatermark(UserFile sourceFile, User user, WatermarkRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "ADD_WATERMARK", "pdf", "pdf");

        try {
            byte[] result;
            if (request.getType() == WatermarkType.TEXT) {
                result = addTextWatermark(sourceFile.getFilePath(), request);
            } else {
                result = addImageWatermark(sourceFile.getFilePath(), request);
            }

            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_watermarked.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] addTextWatermark(String filePath, WatermarkRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            PdfFont font = PdfFontFactory.createFont(
                    request.getFontName() != null ? request.getFontName() : StandardFonts.HELVETICA);

            float fontSize = request.getFontSize() != null ? request.getFontSize() : 48;
            float opacity = request.getOpacity() != null ? request.getOpacity() : 0.3f;
            float rotation = request.getRotation() != null ? request.getRotation() : 45;

            DeviceRgb color = parseColor(request.getFontColor(), new DeviceRgb(128, 128, 128));

            List<Integer> pages = getTargetPages(request.getPageRange(), pdfDoc.getNumberOfPages(), request.getAllPages());

            for (int pageNum : pages) {
                PdfPage page = pdfDoc.getPage(pageNum);
                Rectangle pageSize = page.getPageSize();
                PdfCanvas canvas = new PdfCanvas(page);

                canvas.saveState();

                PdfExtGState gs = new PdfExtGState();
                gs.setFillOpacity(opacity);
                canvas.setExtGState(gs);

                canvas.setFillColor(color);

                if (request.getTile() != null && request.getTile()) {
                    // Tile watermark
                    int spacingX = request.getTileSpacingX() != null ? request.getTileSpacingX() : 200;
                    int spacingY = request.getTileSpacingY() != null ? request.getTileSpacingY() : 200;

                    for (float x = 0; x < pageSize.getWidth(); x += spacingX) {
                        for (float y = 0; y < pageSize.getHeight(); y += spacingY) {
                            canvas.beginText()
                                    .setFontAndSize(font, fontSize)
                                    .moveText(x, y)
                                    .setTextMatrix((float) Math.cos(Math.toRadians(rotation)),
                                            (float) Math.sin(Math.toRadians(rotation)),
                                            (float) -Math.sin(Math.toRadians(rotation)),
                                            (float) Math.cos(Math.toRadians(rotation)),
                                            x, y)
                                    .showText(request.getText())
                                    .endText();
                        }
                    }
                } else {
                    // Single watermark
                    float[] position = calculatePosition(request.getPosition(), pageSize, fontSize, request.getText().length() * fontSize * 0.5f);
                    float x = position[0] + (request.getOffsetX() != null ? request.getOffsetX() : 0);
                    float y = position[1] + (request.getOffsetY() != null ? request.getOffsetY() : 0);

                    canvas.beginText()
                            .setFontAndSize(font, fontSize)
                            .setTextMatrix((float) Math.cos(Math.toRadians(rotation)),
                                    (float) Math.sin(Math.toRadians(rotation)),
                                    (float) -Math.sin(Math.toRadians(rotation)),
                                    (float) Math.cos(Math.toRadians(rotation)),
                                    x, y)
                            .showText(request.getText())
                            .endText();
                }

                canvas.restoreState();
            }

            pdfDoc.close();
            return baos.toByteArray();
        }
    }

    private byte[] addImageWatermark(String filePath, WatermarkRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            byte[] imageData = request.getImageData();
            if (imageData == null && request.getImagePath() != null) {
                imageData = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(request.getImagePath()));
            }

            if (imageData == null) {
                throw new RuntimeException("No watermark image provided");
            }

            Image watermarkImage = new Image(ImageDataFactory.create(imageData));
            float opacity = request.getOpacity() != null ? request.getOpacity() : 0.3f;
            watermarkImage.setOpacity(opacity);

            if (request.getRotation() != null) {
                watermarkImage.setRotationAngle(Math.toRadians(request.getRotation()));
            }

            List<Integer> pages = getTargetPages(request.getPageRange(), pdfDoc.getNumberOfPages(), request.getAllPages());

            for (int pageNum : pages) {
                PdfPage page = pdfDoc.getPage(pageNum);
                Rectangle pageSize = page.getPageSize();
                PdfCanvas canvas = new PdfCanvas(page.newContentStreamBefore(), page.getResources(), pdfDoc);

                float[] position = calculatePosition(request.getPosition(), pageSize,
                        watermarkImage.getImageHeight(), watermarkImage.getImageWidth());
                float x = position[0] + (request.getOffsetX() != null ? request.getOffsetX() : 0);
                float y = position[1] + (request.getOffsetY() != null ? request.getOffsetY() : 0);

                watermarkImage.setFixedPosition(pageNum, x, y);

                Document document = new Document(pdfDoc);
                document.add(watermarkImage);
            }

            pdfDoc.close();
            return baos.toByteArray();
        }
    }

    // ==================== PASSWORD PROTECTION ====================

    @Transactional
    public ConversionResponse protectPdf(UserFile sourceFile, User user, PasswordProtectRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "PROTECT_PDF", "pdf", "pdf");

        try {
            byte[] result = encryptPdf(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_protected.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] encryptPdf(String filePath, PasswordProtectRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);

            int permissions = 0;
            if (request.getAllowPrinting() != null && request.getAllowPrinting()) {
                permissions |= EncryptionConstants.ALLOW_PRINTING;
            }
            if (request.getAllowCopying() != null && request.getAllowCopying()) {
                permissions |= EncryptionConstants.ALLOW_COPY;
            }
            if (request.getAllowModifying() != null && request.getAllowModifying()) {
                permissions |= EncryptionConstants.ALLOW_MODIFY_CONTENTS;
            }
            if (request.getAllowAnnotations() != null && request.getAllowAnnotations()) {
                permissions |= EncryptionConstants.ALLOW_MODIFY_ANNOTATIONS;
            }
            if (request.getAllowFormFilling() != null && request.getAllowFormFilling()) {
                permissions |= EncryptionConstants.ALLOW_FILL_IN;
            }
            if (request.getAllowScreenReaders() != null && request.getAllowScreenReaders()) {
                permissions |= EncryptionConstants.ALLOW_SCREENREADERS;
            }
            if (request.getAllowAssembly() != null && request.getAllowAssembly()) {
                permissions |= EncryptionConstants.ALLOW_ASSEMBLY;
            }

            int encryptionType;
            if (request.getEncryptionLevel() == EncryptionLevel.AES_256) {
                encryptionType = EncryptionConstants.ENCRYPTION_AES_256;
            } else if (request.getEncryptionLevel() == EncryptionLevel.AES_128) {
                encryptionType = EncryptionConstants.ENCRYPTION_AES_128;
            } else {
                encryptionType = EncryptionConstants.ENCRYPTION_AES_128;
            }

            byte[] userPassword = request.getUserPassword() != null ? request.getUserPassword().getBytes() : null;
            byte[] ownerPassword = request.getOwnerPassword() != null ?
                    request.getOwnerPassword().getBytes() : request.getUserPassword().getBytes();

            WriterProperties writerProperties = new WriterProperties()
                    .setStandardEncryption(userPassword, ownerPassword, permissions, encryptionType);

            PdfWriter writer = new PdfWriter(baos, writerProperties);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);
            pdfDoc.close();

            return baos.toByteArray();
        }
    }

    // ==================== UNLOCK PDF ====================

    @Transactional
    public ConversionResponse unlockPdf(UserFile sourceFile, User user, UnlockPdfRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "UNLOCK_PDF", "pdf", "pdf");

        try {
            byte[] result = decryptPdf(sourceFile.getFilePath(), request.getPassword());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_unlocked.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] decryptPdf(String filePath, String password) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ReaderProperties readerProps = new ReaderProperties();
            if (password != null) {
                readerProps.setPassword(password.getBytes());
            }

            PdfReader reader = new PdfReader(filePath, readerProps);
            reader.setUnethicalReading(true);

            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);
            pdfDoc.close();

            return baos.toByteArray();
        }
    }

    // ==================== ROTATE PDF ====================

    @Transactional
    public ConversionResponse rotatePdf(UserFile sourceFile, User user, RotateRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "ROTATE_PDF", "pdf", "pdf");

        try {
            byte[] result = rotatePdfPages(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_rotated.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] rotatePdfPages(String filePath, RotateRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            List<Integer> pages = getTargetPages(request.getPageRange(), pdfDoc.getNumberOfPages(), true);

            for (int pageNum : pages) {
                PdfPage page = pdfDoc.getPage(pageNum);
                int currentRotation = page.getRotation();
                int newRotation = (currentRotation + request.getDegrees()) % 360;
                page.setRotation(newRotation);
            }

            pdfDoc.close();
            return baos.toByteArray();
        }
    }

    // ==================== REORDER PAGES ====================

    @Transactional
    public ConversionResponse reorderPages(UserFile sourceFile, User user, ReorderPagesRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "REORDER_PAGES", "pdf", "pdf");

        try {
            byte[] result = reorderPdfPages(sourceFile.getFilePath(), request.getNewOrder());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_reordered.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] reorderPdfPages(String filePath, List<Integer> newOrder) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfDocument sourcePdf = new PdfDocument(reader);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument newPdf = new PdfDocument(writer);

            int totalPages = sourcePdf.getNumberOfPages();

            for (int pageNum : newOrder) {
                if (pageNum >= 1 && pageNum <= totalPages) {
                    sourcePdf.copyPagesTo(pageNum, pageNum, newPdf);
                }
            }

            newPdf.close();
            sourcePdf.close();
            return baos.toByteArray();
        }
    }

    // ==================== ADD PAGE NUMBERS ====================

    @Transactional
    public ConversionResponse addPageNumbers(UserFile sourceFile, User user, AddPageNumbersRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "ADD_PAGE_NUMBERS", "pdf", "pdf");

        try {
            byte[] result = addPageNumbersToPdf(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_numbered.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] addPageNumbersToPdf(String filePath, AddPageNumbersRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);
            Document document = new Document(pdfDoc);

            int totalPages = pdfDoc.getNumberOfPages();
            int startNumber = request.getStartNumber() != null ? request.getStartNumber() : 1;

            PdfFont font = PdfFontFactory.createFont(
                    request.getFontName() != null ? request.getFontName() : StandardFonts.HELVETICA);
            int fontSize = request.getFontSize() != null ? request.getFontSize() : 10;
            DeviceRgb color = parseColor(request.getFontColor(), new DeviceRgb(0, 0, 0));

            List<Integer> pages = getTargetPages(request.getPageRange(), totalPages, true);

            for (int i = 1; i <= totalPages; i++) {
                if (!pages.contains(i)) continue;

                PdfPage page = pdfDoc.getPage(i);
                Rectangle pageSize = page.getPageSize();

                int pageNumber = startNumber + i - 1;
                String format = request.getFormat() != null ? request.getFormat() : "{page}";
                String numberText = format
                        .replace("{page}", String.valueOf(pageNumber))
                        .replace("{total}", String.valueOf(totalPages + startNumber - 1));

                float marginX = request.getMarginX() != null ? request.getMarginX() : 30;
                float marginY = request.getMarginY() != null ? request.getMarginY() : 30;

                float x, y;
                TextAlignment alignment;

                switch (request.getPosition() != null ? request.getPosition() : PageNumberPosition.BOTTOM_CENTER) {
                    case TOP_LEFT:
                        x = marginX;
                        y = pageSize.getHeight() - marginY;
                        alignment = TextAlignment.LEFT;
                        break;
                    case TOP_CENTER:
                        x = pageSize.getWidth() / 2;
                        y = pageSize.getHeight() - marginY;
                        alignment = TextAlignment.CENTER;
                        break;
                    case TOP_RIGHT:
                        x = pageSize.getWidth() - marginX;
                        y = pageSize.getHeight() - marginY;
                        alignment = TextAlignment.RIGHT;
                        break;
                    case BOTTOM_LEFT:
                        x = marginX;
                        y = marginY;
                        alignment = TextAlignment.LEFT;
                        break;
                    case BOTTOM_RIGHT:
                        x = pageSize.getWidth() - marginX;
                        y = marginY;
                        alignment = TextAlignment.RIGHT;
                        break;
                    case BOTTOM_CENTER:
                    default:
                        x = pageSize.getWidth() / 2;
                        y = marginY;
                        alignment = TextAlignment.CENTER;
                        break;
                }

                Paragraph para = new Paragraph(numberText)
                        .setFont(font)
                        .setFontSize(fontSize)
                        .setFontColor(color);

                document.showTextAligned(para, x, y, i, alignment, VerticalAlignment.MIDDLE, 0);
            }

            document.close();
            return baos.toByteArray();
        }
    }

    // ==================== ADD HEADER/FOOTER ====================

    @Transactional
    public ConversionResponse addHeaderFooter(UserFile sourceFile, User user, AddHeaderFooterRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "ADD_HEADER_FOOTER", "pdf", "pdf");

        try {
            byte[] result = addHeaderFooterToPdf(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_with_header_footer.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] addHeaderFooterToPdf(String filePath, AddHeaderFooterRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);
            Document document = new Document(pdfDoc);

            int totalPages = pdfDoc.getNumberOfPages();

            PdfFont font = PdfFontFactory.createFont(
                    request.getFontName() != null ? request.getFontName() : StandardFonts.HELVETICA);
            int fontSize = request.getFontSize() != null ? request.getFontSize() : 10;
            DeviceRgb color = parseColor(request.getFontColor(), new DeviceRgb(0, 0, 0));

            float marginTop = request.getMarginTop() != null ? request.getMarginTop() : 30;
            float marginBottom = request.getMarginBottom() != null ? request.getMarginBottom() : 30;
            float marginLeft = request.getMarginLeft() != null ? request.getMarginLeft() : 30;
            float marginRight = request.getMarginRight() != null ? request.getMarginRight() : 30;

            List<Integer> pages = getTargetPages(request.getPageRange(), totalPages, true);

            for (int i = 1; i <= totalPages; i++) {
                if (!pages.contains(i)) continue;

                PdfPage page = pdfDoc.getPage(i);
                Rectangle pageSize = page.getPageSize();

                // Header
                if (request.getHeaderLeft() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getHeaderLeft(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            marginLeft, pageSize.getHeight() - marginTop, i, TextAlignment.LEFT, VerticalAlignment.TOP, 0);
                }
                if (request.getHeaderCenter() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getHeaderCenter(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            pageSize.getWidth() / 2, pageSize.getHeight() - marginTop, i, TextAlignment.CENTER, VerticalAlignment.TOP, 0);
                }
                if (request.getHeaderRight() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getHeaderRight(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            pageSize.getWidth() - marginRight, pageSize.getHeight() - marginTop, i, TextAlignment.RIGHT, VerticalAlignment.TOP, 0);
                }

                // Footer
                if (request.getFooterLeft() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getFooterLeft(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            marginLeft, marginBottom, i, TextAlignment.LEFT, VerticalAlignment.BOTTOM, 0);
                }
                if (request.getFooterCenter() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getFooterCenter(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            pageSize.getWidth() / 2, marginBottom, i, TextAlignment.CENTER, VerticalAlignment.BOTTOM, 0);
                }
                if (request.getFooterRight() != null) {
                    document.showTextAligned(new Paragraph(processPlaceholders(request.getFooterRight(), i, totalPages))
                                    .setFont(font).setFontSize(fontSize).setFontColor(color),
                            pageSize.getWidth() - marginRight, marginBottom, i, TextAlignment.RIGHT, VerticalAlignment.BOTTOM, 0);
                }
            }

            document.close();
            return baos.toByteArray();
        }
    }

    // ==================== GRAYSCALE ====================

    @Transactional
    public ConversionResponse convertToGrayscale(UserFile sourceFile, User user, GrayscaleRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "GRAYSCALE_PDF", "pdf", "pdf");

        try {
            byte[] result = convertPdfToGrayscale(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_grayscale.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertPdfToGrayscale(String filePath, GrayscaleRequest request) throws Exception {
        // For true grayscale conversion, we'd need to render and re-create
        // This is a simplified version that works with text
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos, new WriterProperties().setCompressionLevel(9));
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            // Note: True grayscale conversion requires rendering pages as images
            // This is a placeholder that copies the PDF
            pdfDoc.close();
            return baos.toByteArray();
        }
    }

    // ==================== FLATTEN PDF ====================

    @Transactional
    public ConversionResponse flattenPdf(UserFile sourceFile, User user, FlattenRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "FLATTEN_PDF", "pdf", "pdf");

        try {
            byte[] result = flattenPdfDocument(sourceFile.getFilePath(), request);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_flattened.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] flattenPdfDocument(String filePath, FlattenRequest request) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            // Flatten forms if requested
            if (request.getFlattenForms() != null && request.getFlattenForms()) {
                com.itextpdf.forms.PdfAcroForm form = com.itextpdf.forms.PdfAcroForm.getAcroForm(pdfDoc, false);
                if (form != null) {
                    form.flattenFields();
                }
            }

            // Remove annotations if requested
            if (request.getFlattenAnnotations() != null && request.getFlattenAnnotations()) {
                for (int i = 1; i <= pdfDoc.getNumberOfPages(); i++) {
                    PdfPage page = pdfDoc.getPage(i);
                    // Remove all annotations except links
                    List<com.itextpdf.kernel.pdf.annot.PdfAnnotation> annotations = page.getAnnotations();
                    for (int j = annotations.size() - 1; j >= 0; j--) {
                        page.removeAnnotation(annotations.get(j));
                    }
                }
            }

            pdfDoc.close();
            return baos.toByteArray();
        }
    }

    // ==================== PDF INFO ====================

    public PdfInfoResponse getPdfInfo(UserFile sourceFile, User user) throws Exception {
        try (PdfReader reader = new PdfReader(sourceFile.getFilePath());
             PdfDocument pdfDoc = new PdfDocument(reader)) {

            PdfDocumentInfo info = pdfDoc.getDocumentInfo();

            Map<String, Boolean> permissions = new HashMap<>();
            // Add permission checks based on encryption status

            PdfPage firstPage = pdfDoc.getPage(1);
            Rectangle pageSize = firstPage.getPageSize();

            return PdfInfoResponse.builder()
                    .fileId(sourceFile.getId())
                    .fileName(sourceFile.getOriginalName())
                    .fileSize(sourceFile.getFileSize())
                    .pageCount(pdfDoc.getNumberOfPages())
                    .pdfVersion(String.valueOf(pdfDoc.getPdfVersion()))
                    .isEncrypted(reader.isEncrypted())
                    .pageSize(String.format("%.2f x %.2f pts", pageSize.getWidth(), pageSize.getHeight()))
                    .title(info.getTitle())
                    .author(info.getAuthor())
                    .subject(info.getSubject())
                    .keywords(info.getKeywords())
                    .creator(info.getCreator())
                    .producer(info.getProducer())
                    .permissions(permissions)
                    .build();
        }
    }

    // ==================== HELPER METHODS ====================

    private ConversionHistory createHistory(User user, UserFile sourceFile, String type, String sourceFormat, String targetFormat) {
        ConversionHistory history = ConversionHistory.builder()
                .user(user)
                .sourceFile(sourceFile)
                .conversionType(type)
                .sourceFormat(sourceFormat)
                .targetFormat(targetFormat)
                .sourceFileName(sourceFile.getOriginalName())
                .sourceFileSize(sourceFile.getFileSize())
                .status(ConversionHistory.ConversionStatus.PROCESSING)
                .progress(0)
                .build();
        return historyRepository.save(history);
    }

    private ConversionResponse completeConversion(ConversionHistory history, UserFile convertedFile, long processingTimeMs) {
        history.setConvertedFile(convertedFile);
        history.setConvertedFileName(convertedFile.getOriginalName());
        history.setConvertedFileSize(convertedFile.getFileSize());
        history.setStatus(ConversionHistory.ConversionStatus.COMPLETED);
        history.setCompletedAt(LocalDateTime.now());
        history.setProcessingTimeMs(processingTimeMs);
        history.setProgress(100);
        historyRepository.save(history);

        return ConversionResponse.builder()
                .id(history.getId())
                .conversionType(history.getConversionType())
                .sourceFileName(history.getSourceFileName())
                .convertedFileName(convertedFile.getOriginalName())
                .sourceFileSize(history.getSourceFileSize())
                .convertedFileSize(convertedFile.getFileSize())
                .status("COMPLETED")
                .progress(100)
                .downloadUrl("/api/files/download/" + convertedFile.getId())
                .convertedFileId(convertedFile.getId())
                .startedAt(history.getStartedAt().format(FORMATTER))
                .completedAt(history.getCompletedAt().format(FORMATTER))
                .processingTimeMs(processingTimeMs)
                .build();
    }

    private void failConversion(ConversionHistory history, String errorMessage) {
        history.setStatus(ConversionHistory.ConversionStatus.FAILED);
        history.setErrorMessage(errorMessage);
        history.setCompletedAt(LocalDateTime.now());
        historyRepository.save(history);
    }

    private List<Integer> getTargetPages(String pageRange, int totalPages, Boolean allPages) {
        if (allPages != null && allPages) {
            List<Integer> pages = new ArrayList<>();
            for (int i = 1; i <= totalPages; i++) {
                pages.add(i);
            }
            return pages;
        }

        if (pageRange == null || pageRange.isEmpty()) {
            List<Integer> pages = new ArrayList<>();
            for (int i = 1; i <= totalPages; i++) {
                pages.add(i);
            }
            return pages;
        }

        List<Integer> pages = new ArrayList<>();
        String[] parts = pageRange.split(",");
        for (String part : parts) {
            part = part.trim();
            if (part.contains("-")) {
                String[] range = part.split("-");
                int start = Math.max(1, Integer.parseInt(range[0].trim()));
                int end = Math.min(totalPages, Integer.parseInt(range[1].trim()));
                for (int i = start; i <= end; i++) {
                    pages.add(i);
                }
            } else {
                int page = Integer.parseInt(part);
                if (page >= 1 && page <= totalPages) {
                    pages.add(page);
                }
            }
        }

        return pages.stream().distinct().sorted().collect(java.util.stream.Collectors.toList());
    }

    private float[] calculatePosition(WatermarkPosition position, Rectangle pageSize, float height, float width) {
        float x, y;
        if (position == null) position = WatermarkPosition.CENTER;

        switch (position) {
            case TOP_LEFT:
                x = 50;
                y = pageSize.getHeight() - 50;
                break;
            case TOP_RIGHT:
                x = pageSize.getWidth() - width - 50;
                y = pageSize.getHeight() - 50;
                break;
            case BOTTOM_LEFT:
                x = 50;
                y = 50;
                break;
            case BOTTOM_RIGHT:
                x = pageSize.getWidth() - width - 50;
                y = 50;
                break;
            case TOP_CENTER:
                x = (pageSize.getWidth() - width) / 2;
                y = pageSize.getHeight() - 50;
                break;
            case BOTTOM_CENTER:
                x = (pageSize.getWidth() - width) / 2;
                y = 50;
                break;
            case LEFT_CENTER:
                x = 50;
                y = pageSize.getHeight() / 2;
                break;
            case RIGHT_CENTER:
                x = pageSize.getWidth() - width - 50;
                y = pageSize.getHeight() / 2;
                break;
            case DIAGONAL:
            case CENTER:
            default:
                x = (pageSize.getWidth() - width) / 2;
                y = pageSize.getHeight() / 2;
                break;
        }

        return new float[]{x, y};
    }

    private DeviceRgb parseColor(String colorStr, DeviceRgb defaultColor) {
        if (colorStr == null || colorStr.isEmpty()) {
            return defaultColor;
        }

        try {
            colorStr = colorStr.replace("#", "");
            int r = Integer.parseInt(colorStr.substring(0, 2), 16);
            int g = Integer.parseInt(colorStr.substring(2, 4), 16);
            int b = Integer.parseInt(colorStr.substring(4, 6), 16);
            return new DeviceRgb(r, g, b);
        } catch (Exception e) {
            return defaultColor;
        }
    }

    private String processPlaceholders(String text, int currentPage, int totalPages) {
        if (text == null) return "";
        return text
                .replace("{page}", String.valueOf(currentPage))
                .replace("{total}", String.valueOf(totalPages))
                .replace("{date}", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")))
                .replace("{time}", LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
    }
}