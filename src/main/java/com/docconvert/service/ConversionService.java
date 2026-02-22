package com.docconvert.service;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.*;
import com.docconvert.repository.*;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.*;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.Cell as PoiCell;
import org.apache.poi.util.Units;
import org.apache.poi.xslf.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConversionService {

    private final ConversionHistoryRepository historyRepository;
    private final OcrResultRepository ocrResultRepository;
    private final UserFileRepository fileRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final WebhookService webhookService;

    @Value("${tesseract.data.path:tessdata}")
    private String tesseractDataPath;

    @Value("${app.conversion.image-dpi:150}")
    private int imageDpi;

    @Value("${app.conversion.jpeg-quality:0.85}")
    private float jpegQuality;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ==================== HISTORY MANAGEMENT ====================

    @Transactional
    public long clearUserHistory(User user) {
        long count = historyRepository.countByUserId(user.getId());
        historyRepository.deleteByUserId(user.getId());
        return count;
    }

    public List<ConversionResponse> getConversionHistory(User user) {
        return historyRepository.findByUserIdOrderByStartedAtDesc(user.getId())
                .stream()
                .map(this::mapToConversionResponse)
                .collect(Collectors.toList());
    }

    public DashboardStats getStats(User user) {
        long conversions = historyRepository.countByUserId(user.getId());
        long ocrScans = ocrResultRepository.countByUserId(user.getId());
        long successfulConversions = historyRepository.countByUserIdAndStatus(
                user.getId(), ConversionHistory.ConversionStatus.COMPLETED);

        Map<String, Long> conversionsByType = new HashMap<>();
        historyRepository.countByConversionType(user.getId()).forEach(row -> {
            conversionsByType.put((String) row[0], (Long) row[1]);
        });

        return DashboardStats.builder()
                .totalConversions(conversions)
                .ocrScans(ocrScans)
                .conversionsByType(conversionsByType)
                .build();
    }

    // ==================== WORD TO PDF ====================

    @Transactional
    public ConversionResponse wordToPdf(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "WORD_TO_PDF", "docx", "pdf");

        try {
            byte[] pdfBytes;
            String filePath = sourceFile.getFilePath();

            if (filePath.toLowerCase().endsWith(".docx")) {
                pdfBytes = convertDocxToPdf(filePath);
            } else if (filePath.toLowerCase().endsWith(".doc")) {
                pdfBytes = convertDocToPdf(filePath);
            } else {
                throw new RuntimeException("Unsupported Word format. Supported: .doc, .docx");
            }

            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.(docx?|DOCX?)$", ".pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(pdfBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            ConversionResponse response = completeConversion(history, convertedFile, processingTime);

            // Send notifications
            notificationService.notifyConversionComplete(user, outputFileName, convertedFile.getId());
            webhookService.triggerWebhook(user, "conversion.completed", Map.of(
                    "fileId", convertedFile.getId(),
                    "fileName", outputFileName,
                    "conversionType", "WORD_TO_PDF"
            ));

            return response;
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            notificationService.notifyConversionFailed(user, sourceFile.getOriginalName(), e.getMessage());
            throw e;
        }
    }

    private byte[] convertDocxToPdf(String filePath) throws Exception {
        try (FileInputStream fis = new FileInputStream(filePath);
             XWPFDocument document = new XWPFDocument(fis);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document doc = new Document(pdfDoc, PageSize.A4);
            doc.setMargins(50, 50, 50, 50);

            PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
            PdfFont italicFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_OBLIQUE);

            // Process paragraphs
            for (XWPFParagraph para : document.getParagraphs()) {
                if (para.getText().trim().isEmpty()) {
                    doc.add(new Paragraph("\n").setFont(font));
                    continue;
                }

                Paragraph pdfPara = new Paragraph();

                for (XWPFRun run : para.getRuns()) {
                    String text = run.getText(0);
                    if (text != null && !text.isEmpty()) {
                        Text pdfText = new Text(text);

                        // Apply font based on styling
                        if (run.isBold() && run.isItalic()) {
                            pdfText.setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLDOBLIQUE));
                        } else if (run.isBold()) {
                            pdfText.setFont(boldFont);
                        } else if (run.isItalic()) {
                            pdfText.setFont(italicFont);
                        } else {
                            pdfText.setFont(font);
                        }

                        if (run.getUnderline() != UnderlinePatterns.NONE) {
                            pdfText.setUnderline();
                        }

                        if (run.getFontSizeAsDouble() != null && run.getFontSizeAsDouble() > 0) {
                            pdfText.setFontSize(run.getFontSizeAsDouble().floatValue());
                        } else {
                            pdfText.setFontSize(11);
                        }

                        // Handle color
                        String color = run.getColor();
                        if (color != null && !color.isEmpty()) {
                            try {
                                int r = Integer.parseInt(color.substring(0, 2), 16);
                                int g = Integer.parseInt(color.substring(2, 4), 16);
                                int b = Integer.parseInt(color.substring(4, 6), 16);
                                pdfText.setFontColor(new com.itextpdf.kernel.colors.DeviceRgb(r, g, b));
                            } catch (Exception ignored) {}
                        }

                        pdfPara.add(pdfText);
                    }
                }

                // Apply paragraph alignment
                switch (para.getAlignment()) {
                    case CENTER -> pdfPara.setTextAlignment(TextAlignment.CENTER);
                    case RIGHT -> pdfPara.setTextAlignment(TextAlignment.RIGHT);
                    case BOTH -> pdfPara.setTextAlignment(TextAlignment.JUSTIFIED);
                    default -> pdfPara.setTextAlignment(TextAlignment.LEFT);
                }

                doc.add(pdfPara);
            }

            // Process tables
            for (XWPFTable table : document.getTables()) {
                int numCols = 0;
                for (XWPFTableRow row : table.getRows()) {
                    numCols = Math.max(numCols, row.getTableCells().size());
                }

                if (numCols > 0) {
                    Table pdfTable = new Table(UnitValue.createPercentArray(numCols)).useAllAvailableWidth();
                    pdfTable.setMarginTop(10);
                    pdfTable.setMarginBottom(10);

                    boolean isHeader = true;
                    for (XWPFTableRow row : table.getRows()) {
                        for (int i = 0; i < numCols; i++) {
                            Cell pdfCell = new Cell();
                            if (i < row.getTableCells().size()) {
                                XWPFTableCell cell = row.getTableCells().get(i);
                                Paragraph cellPara = new Paragraph(cell.getText()).setFont(font).setFontSize(10);
                                if (isHeader) {
                                    cellPara.setFont(boldFont);
                                    pdfCell.setBackgroundColor(ColorConstants.LIGHT_GRAY);
                                }
                                pdfCell.add(cellPara);
                            }
                            pdfCell.setBorder(new SolidBorder(ColorConstants.GRAY, 0.5f));
                            pdfCell.setPadding(5);
                            pdfTable.addCell(pdfCell);
                        }
                        isHeader = false;
                    }
                    doc.add(pdfTable);
                }
            }

            // Process images
            for (XWPFPictureData pictureData : document.getAllPictures()) {
                try {
                    Image img = new Image(ImageDataFactory.create(pictureData.getData()));
                    img.setAutoScale(true);
                    img.setMaxWidth(450);
                    img.setMarginTop(10);
                    img.setMarginBottom(10);
                    doc.add(img);
                } catch (Exception e) {
                    log.warn("Could not add image to PDF: {}", e.getMessage());
                }
            }

            doc.close();
            return baos.toByteArray();
        }
    }

    private byte[] convertDocToPdf(String filePath) throws Exception {
        try (FileInputStream fis = new FileInputStream(filePath);
             HWPFDocument document = new HWPFDocument(fis);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            WordExtractor extractor = new WordExtractor(document);
            String text = extractor.getText();

            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document doc = new Document(pdfDoc, PageSize.A4);
            doc.setMargins(50, 50, 50, 50);

            PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);

            for (String paragraph : text.split("\r\n|\r|\n")) {
                if (!paragraph.trim().isEmpty()) {
                    doc.add(new Paragraph(paragraph).setFont(font).setFontSize(11));
                } else {
                    doc.add(new Paragraph("\n"));
                }
            }

            doc.close();
            extractor.close();
            return baos.toByteArray();
        }
    }

    // ==================== PDF TO WORD ====================

    @Transactional
    public ConversionResponse pdfToWord(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "PDF_TO_WORD", "pdf", "docx");

        try {
            byte[] docxBytes = convertPdfToDocx(sourceFile.getFilePath());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", ".docx");
            UserFile convertedFile = fileStorageService.storeConvertedFile(docxBytes, outputFileName,
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertPdfToDocx(String filePath) throws Exception {
        try (PDDocument pdfDocument = Loader.loadPDF(new File(filePath));
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            XWPFDocument document = new XWPFDocument();
            PDFTextStripper stripper = new PDFTextStripper();
            PDFRenderer renderer = new PDFRenderer(pdfDocument);

            for (int i = 0; i < pdfDocument.getNumberOfPages(); i++) {
                // Add page header
                XWPFParagraph pageHeader = document.createParagraph();
                pageHeader.setAlignment(ParagraphAlignment.CENTER);
                XWPFRun headerRun = pageHeader.createRun();
                headerRun.setText("— Page " + (i + 1) + " —");
                headerRun.setBold(true);
                headerRun.setFontSize(10);
                headerRun.setColor("808080");
                headerRun.addBreak();

                // Extract text from this page
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                String pageText = stripper.getText(pdfDocument);

                // Check if page has text
                if (pageText.trim().length() > 50) {
                    // Add text paragraphs
                    String[] paragraphs = pageText.split("\n\n");
                    for (String paraText : paragraphs) {
                        if (!paraText.trim().isEmpty()) {
                            XWPFParagraph para = document.createParagraph();
                            XWPFRun run = para.createRun();
                            run.setText(paraText.trim());
                            run.setFontSize(11);
                        }
                    }
                } else {
                    // Page is likely image-based, render and embed
                    try {
                        BufferedImage pageImage = renderer.renderImageWithDPI(i, 150, ImageType.RGB);
                        ByteArrayOutputStream imgBaos = new ByteArrayOutputStream();
                        ImageIO.write(pageImage, "PNG", imgBaos);

                        XWPFParagraph imgPara = document.createParagraph();
                        imgPara.setAlignment(ParagraphAlignment.CENTER);
                        XWPFRun imgRun = imgPara.createRun();
                        imgRun.addPicture(new ByteArrayInputStream(imgBaos.toByteArray()),
                                XWPFDocument.PICTURE_TYPE_PNG, "page_" + (i + 1) + ".png",
                                Units.toEMU(450), Units.toEMU(600));
                    } catch (Exception e) {
                        log.warn("Could not add page image: {}", e.getMessage());
                    }
                }

                // Add page break
                if (i < pdfDocument.getNumberOfPages() - 1) {
                    XWPFParagraph breakPara = document.createParagraph();
                    breakPara.setPageBreak(true);
                }
            }

            document.write(baos);
            document.close();
            return baos.toByteArray();
        }
    }

    // ==================== PDF COMPRESSION ====================

    @Transactional
    public ConversionResponse compressPdf(UserFile sourceFile, User user, String compressionLevel) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "COMPRESS_PDF", "pdf", "pdf");

        try {
            byte[] compressedBytes = compressPdfFile(sourceFile.getFilePath(), compressionLevel);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_compressed.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(compressedBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            ConversionResponse response = completeConversion(history, convertedFile, processingTime);

            // Calculate compression ratio
            double ratio = 1.0 - ((double) compressedBytes.length / sourceFile.getFileSize());
            log.info("PDF compression: {} -> {} bytes ({}% reduction)",
                    sourceFile.getFileSize(), compressedBytes.length, (int)(ratio * 100));

            return response;
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] compressPdfFile(String filePath, String level) throws Exception {
        float imageQuality;
        int renderDpi;

        switch (level.toLowerCase()) {
            case "high":
                imageQuality = 0.3f;
                renderDpi = 72;
                break;
            case "low":
                imageQuality = 0.8f;
                renderDpi = 200;
                break;
            case "medium":
            default:
                imageQuality = 0.5f;
                renderDpi = 150;
                break;
        }

        File originalFile = new File(filePath);
        long originalSize = originalFile.length();

        // First try stream compression only
        byte[] streamCompressed = compressPdfStreamsOnly(filePath);
        if (streamCompressed.length < originalSize * 0.9) {
            return streamCompressed;
        }

        // If not effective, use image-based compression
        try (PDDocument document = Loader.loadPDF(originalFile);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            PDFRenderer renderer = new PDFRenderer(document);

            PdfWriter writer = new PdfWriter(baos, new WriterProperties()
                    .setCompressionLevel(9)
                    .setFullCompressionMode(true));
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document doc = new Document(pdfDoc);

            for (int i = 0; i < document.getNumberOfPages(); i++) {
                PDPage page = document.getPage(i);
                PDRectangle mediaBox = page.getMediaBox();

                BufferedImage pageImage = renderer.renderImageWithDPI(i, renderDpi, ImageType.RGB);

                ByteArrayOutputStream imgBaos = new ByteArrayOutputStream();
                Thumbnails.of(pageImage)
                        .scale(1.0)
                        .outputQuality(imageQuality)
                        .outputFormat("jpg")
                        .toOutputStream(imgBaos);

                PageSize pageSize = new PageSize(mediaBox.getWidth(), mediaBox.getHeight());
                pdfDoc.addNewPage(pageSize);

                Image img = new Image(ImageDataFactory.create(imgBaos.toByteArray()));
                img.setFixedPosition(i + 1, 0, 0);
                img.setWidth(pageSize.getWidth());
                img.setHeight(pageSize.getHeight());
                doc.add(img);
            }

            doc.close();

            byte[] result = baos.toByteArray();

            // Return smaller result
            if (result.length < streamCompressed.length) {
                return result;
            }
            return streamCompressed;
        }
    }

    private byte[] compressPdfStreamsOnly(String filePath) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfWriter writer = new PdfWriter(baos, new WriterProperties()
                    .setCompressionLevel(9)
                    .setFullCompressionMode(true));

            PdfDocument pdfDoc = new PdfDocument(reader, writer);
            pdfDoc.close();

            return baos.toByteArray();
        }
    }

    // ==================== EXCEL TO PDF ====================

    @Transactional
    public ConversionResponse excelToPdf(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "EXCEL_TO_PDF", "xlsx", "pdf");

        try {
            byte[] pdfBytes = convertExcelToPdf(sourceFile.getFilePath());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.(xlsx?|XLSX?)$", ".pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(pdfBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertExcelToPdf(String filePath) throws Exception {
        try (FileInputStream fis = new FileInputStream(filePath);
             Workbook workbook = new XSSFWorkbook(fis);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document doc = new Document(pdfDoc, PageSize.A4.rotate());
            doc.setMargins(30, 30, 30, 30);

            PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);

                if (sheetIndex > 0) {
                    doc.add(new com.itextpdf.layout.element.AreaBreak());
                }

                // Sheet title
                doc.add(new Paragraph("Sheet: " + sheet.getSheetName())
                        .setFont(boldFont)
                        .setFontSize(14)
                        .setMarginBottom(10));

                if (sheet.getPhysicalNumberOfRows() == 0) {
                    doc.add(new Paragraph("(Empty sheet)").setFont(font).setItalic());
                    continue;
                }

                // Determine columns
                int maxCols = 0;
                for (Row row : sheet) {
                    if (row.getLastCellNum() > maxCols) {
                        maxCols = row.getLastCellNum();
                    }
                }

                if (maxCols == 0) continue;

                // Limit columns for readability
                maxCols = Math.min(maxCols, 15);

                Table table = new Table(UnitValue.createPercentArray(maxCols)).useAllAvailableWidth();
                table.setFontSize(8);

                boolean isHeaderRow = true;
                int rowCount = 0;
                for (Row row : sheet) {
                    if (rowCount++ > 500) break; // Limit rows

                    for (int colIdx = 0; colIdx < maxCols; colIdx++) {
                        PoiCell cell = row.getCell(colIdx);
                        Cell pdfCell = new Cell();

                        String cellValue = getCellValueAsString(cell);
                        Paragraph cellPara = new Paragraph(cellValue).setFont(font);

                        if (isHeaderRow) {
                            cellPara.setFont(boldFont);
                            pdfCell.setBackgroundColor(ColorConstants.LIGHT_GRAY);
                        }

                        pdfCell.add(cellPara);
                        pdfCell.setBorder(new SolidBorder(ColorConstants.GRAY, 0.5f));
                        pdfCell.setPadding(3);
                        table.addCell(pdfCell);
                    }
                    isHeaderRow = false;
                }

                doc.add(table);
            }

            doc.close();
            return baos.toByteArray();
        }
    }

    private String getCellValueAsString(PoiCell cell) {
        if (cell == null) return "";

        try {
            return switch (cell.getCellType()) {
                case STRING -> cell.getStringCellValue();
                case NUMERIC -> {
                    if (DateUtil.isCellDateFormatted(cell)) {
                        yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                    }
                    double value = cell.getNumericCellValue();
                    if (value == Math.floor(value) && value < Long.MAX_VALUE) {
                        yield String.valueOf((long) value);
                    }
                    yield String.format("%.2f", value);
                }
                case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                case FORMULA -> {
                    try {
                        yield String.valueOf(cell.getNumericCellValue());
                    } catch (Exception e) {
                        try {
                            yield cell.getStringCellValue();
                        } catch (Exception e2) {
                            yield cell.getCellFormula();
                        }
                    }
                }
                case BLANK -> "";
                default -> "";
            };
        } catch (Exception e) {
            return "";
        }
    }

    // ==================== PPT TO PDF ====================

    @Transactional
    public ConversionResponse pptToPdf(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "PPT_TO_PDF", "pptx", "pdf");

        try {
            byte[] pdfBytes = convertPptToPdf(sourceFile.getFilePath());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.(pptx?|PPTX?)$", ".pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(pdfBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertPptToPdf(String filePath) throws Exception {
        try (FileInputStream fis = new FileInputStream(filePath);
             XMLSlideShow ppt = new XMLSlideShow(fis);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            java.awt.Dimension pageSize = ppt.getPageSize();

            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            PageSize pdfPageSize = new PageSize(pageSize.width, pageSize.height);
            Document doc = new Document(pdfDoc, pdfPageSize);
            doc.setMargins(0, 0, 0, 0);

            List<XSLFSlide> slides = ppt.getSlides();

            for (int i = 0; i < slides.size(); i++) {
                XSLFSlide slide = slides.get(i);

                // Render slide as image
                BufferedImage slideImage = new BufferedImage(
                        pageSize.width * 2, pageSize.height * 2, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = slideImage.createGraphics();

                // High quality rendering
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

                graphics.scale(2, 2);
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, pageSize.width, pageSize.height);

                slide.draw(graphics);
                graphics.dispose();

                ByteArrayOutputStream imgBaos = new ByteArrayOutputStream();
                ImageIO.write(slideImage, "PNG", imgBaos);

                if (i > 0) {
                    pdfDoc.addNewPage(pdfPageSize);
                }

                Image img = new Image(ImageDataFactory.create(imgBaos.toByteArray()));
                img.setFixedPosition(i + 1, 0, 0);
                img.setWidth(pdfPageSize.getWidth());
                img.setHeight(pdfPageSize.getHeight());
                doc.add(img);
            }

            doc.close();
            return baos.toByteArray();
        }
    }

    // ==================== JPG TO PDF ====================

    @Transactional
    public ConversionResponse jpgToPdf(List<UserFile> sourceFiles, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        UserFile firstFile = sourceFiles.get(0);
        ConversionHistory history = createHistory(user, firstFile, "JPG_TO_PDF", "jpg", "pdf");

        try {
            byte[] pdfBytes = convertImagesToPdf(sourceFiles);
            String outputFileName = "images_" + System.currentTimeMillis() + ".pdf";
            UserFile convertedFile = fileStorageService.storeConvertedFile(pdfBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertImagesToPdf(List<UserFile> imageFiles) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document doc = new Document(pdfDoc);

            for (UserFile imageFile : imageFiles) {
                BufferedImage bufferedImage = ImageIO.read(new File(imageFile.getFilePath()));

                if (bufferedImage == null) {
                    log.warn("Could not read image: {}", imageFile.getOriginalName());
                    continue;
                }

                float width = bufferedImage.getWidth();
                float height = bufferedImage.getHeight();

                // Scale to fit A4 while maintaining aspect ratio
                float maxWidth = 545;
                float maxHeight = 792;

                if (width > maxWidth || height > maxHeight) {
                    float scale = Math.min(maxWidth / width, maxHeight / height);
                    width *= scale;
                    height *= scale;
                }

                PageSize pageSize = new PageSize(width + 50, height + 50);
                pdfDoc.addNewPage(pageSize);

                Image image = new Image(ImageDataFactory.create(imageFile.getFilePath()));
                image.setAutoScale(true);
                image.setMaxWidth(width);
                image.setMaxHeight(height);

                doc.add(image);
            }

            doc.close();
            return baos.toByteArray();
        }
    }

    // ==================== PDF TO JPG ====================

    @Transactional
    public ConversionResponse pdfToJpg(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "PDF_TO_JPG", "pdf", "zip");

        try {
            byte[] zipBytes = convertPdfToImagesZip(sourceFile);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_images.zip");
            UserFile convertedFile = fileStorageService.storeConvertedFile(zipBytes, outputFileName, "application/zip", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertPdfToImagesZip(UserFile sourceFile) throws Exception {
        try (PDDocument document = Loader.loadPDF(new File(sourceFile.getFilePath()));
             ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipArchiveOutputStream zipOut = new ZipArchiveOutputStream(baos)) {

            PDFRenderer renderer = new PDFRenderer(document);
            String baseName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "");

            for (int i = 0; i < document.getNumberOfPages(); i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, imageDpi, ImageType.RGB);

                ByteArrayOutputStream imgBaos = new ByteArrayOutputStream();
                Thumbnails.of(image)
                        .scale(1.0)
                        .outputQuality(jpegQuality)
                        .outputFormat("jpg")
                        .toOutputStream(imgBaos);

                String entryName = String.format("%s_page_%03d.jpg", baseName, i + 1);
                ZipArchiveEntry entry = new ZipArchiveEntry(entryName);
                entry.setSize(imgBaos.size());

                zipOut.putArchiveEntry(entry);
                zipOut.write(imgBaos.toByteArray());
                zipOut.closeArchiveEntry();
            }

            zipOut.finish();
            return baos.toByteArray();
        }
    }

    // ==================== PDF TO PPT ====================

    @Transactional
    public ConversionResponse pdfToPpt(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "PDF_TO_PPT", "pdf", "pptx");

        try {
            byte[] pptBytes = convertPdfToPpt(sourceFile.getFilePath());
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", ".pptx");
            UserFile convertedFile = fileStorageService.storeConvertedFile(pptBytes, outputFileName,
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertPdfToPpt(String filePath) throws Exception {
        try (PDDocument pdfDocument = Loader.loadPDF(new File(filePath));
             XMLSlideShow ppt = new XMLSlideShow();
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            PDFRenderer renderer = new PDFRenderer(pdfDocument);

            if (pdfDocument.getNumberOfPages() > 0) {
                PDRectangle pageSize = pdfDocument.getPage(0).getMediaBox();
                ppt.setPageSize(new java.awt.Dimension(
                        (int) pageSize.getWidth(),
                        (int) pageSize.getHeight()));
            }

            for (int i = 0; i < pdfDocument.getNumberOfPages(); i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, imageDpi, ImageType.RGB);
                ByteArrayOutputStream imgBaos = new ByteArrayOutputStream();
                ImageIO.write(image, "PNG", imgBaos);

                XSLFSlide slide = ppt.createSlide();
                XSLFPictureData pictureData = ppt.addPicture(imgBaos.toByteArray(), PictureType.PNG);
                XSLFPictureShape picture = slide.createPicture(pictureData);

                java.awt.Dimension slideSize = ppt.getPageSize();
                picture.setAnchor(new java.awt.Rectangle(0, 0, slideSize.width, slideSize.height));
            }

            ppt.write(baos);
            return baos.toByteArray();
        }
    }

    // ==================== OCR ====================

    @Transactional
    public OcrResponse performOcr(UserFile sourceFile, User user) throws Exception {
        long startTime = System.currentTimeMillis();

        try {
            Tesseract tesseract = createTesseract();
            String extractedText;

            if (sourceFile.getMimeType() != null && sourceFile.getMimeType().startsWith("image/")) {
                BufferedImage image = ImageIO.read(new File(sourceFile.getFilePath()));
                extractedText = tesseract.doOCR(image);
            } else {
                try (PDDocument document = Loader.loadPDF(new File(sourceFile.getFilePath()))) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    extractedText = stripper.getText(document);

                    if (extractedText.trim().length() < 50) {
                        log.info("PDF appears to be image-based, performing OCR");
                        extractedText = ocrPdfPages(document, tesseract);
                    }
                }
            }

            long processingTime = System.currentTimeMillis() - startTime;

            // Calculate word count
            int wordCount = extractedText.trim().isEmpty() ? 0 : extractedText.split("\\s+").length;

            OcrResult ocrResult = OcrResult.builder()
                    .user(user)
                    .sourceFile(sourceFile)
                    .extractedText(extractedText)
                    .confidence(0.0) // Tesseract 4+ doesn't easily expose confidence
                    .language("eng")
                    .wordCount(wordCount)
                    .characterCount(extractedText.length())
                    .processingTimeMs(processingTime)
                    .build();

            ocrResultRepository.save(ocrResult);

            // Log as conversion
            ConversionHistory history = createHistory(user, sourceFile, "PDF_OCR", "pdf", "txt");
            history.setStatus(ConversionHistory.ConversionStatus.COMPLETED);
            history.setCompletedAt(LocalDateTime.now());
            history.setProcessingTimeMs(processingTime);
            historyRepository.save(history);

            return OcrResponse.builder()
                    .id(ocrResult.getId())
                    .extractedText(extractedText)
                    .confidence(0.0)
                    .language("eng")
                    .wordCount(wordCount)
                    .characterCount(extractedText.length())
                    .processingTimeMs(processingTime)
                    .sourceFileName(sourceFile.getOriginalName())
                    .build();

        } catch (TesseractException e) {
            log.error("OCR failed: {}", e.getMessage());
            throw new RuntimeException("OCR processing failed: " + e.getMessage(), e);
        }
    }

    private Tesseract createTesseract() {
        Tesseract tesseract = new Tesseract();
        tesseract.setDatapath(tesseractDataPath);
        tesseract.setLanguage("eng");
        tesseract.setPageSegMode(1);
        tesseract.setOcrEngineMode(1);
        return tesseract;
    }

    private String ocrPdfPages(PDDocument document, Tesseract tesseract) throws Exception {
        PDFRenderer renderer = new PDFRenderer(document);
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < document.getNumberOfPages(); i++) {
            BufferedImage image = renderer.renderImageWithDPI(i, 300, ImageType.RGB);
            String pageText = tesseract.doOCR(image);
            text.append("=== Page ").append(i + 1).append(" ===\n");
            text.append(pageText).append("\n\n");
        }

        return text.toString();
    }

    // ==================== MERGE PDFs ====================

    @Transactional
    public ConversionResponse mergePdfs(List<UserFile> sourceFiles, User user) throws Exception {
        long startTime = System.currentTimeMillis();
        UserFile firstFile = sourceFiles.get(0);
        ConversionHistory history = createHistory(user, firstFile, "MERGE_PDF", "pdf", "pdf");

        try {
            byte[] mergedBytes = mergePdfFiles(sourceFiles);
            String outputFileName = "merged_" + System.currentTimeMillis() + ".pdf";
            UserFile convertedFile = fileStorageService.storeConvertedFile(mergedBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] mergePdfFiles(List<UserFile> files) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument mergedPdf = new PdfDocument(writer);

            for (UserFile file : files) {
                try (PdfDocument sourcePdf = new PdfDocument(new PdfReader(file.getFilePath()))) {
                    sourcePdf.copyPagesTo(1, sourcePdf.getNumberOfPages(), mergedPdf);
                }
            }

            mergedPdf.close();
            return baos.toByteArray();
        }
    }

    // ==================== SPLIT PDF ====================

    @Transactional
    public ConversionResponse splitPdf(UserFile sourceFile, User user, String pageRange) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "SPLIT_PDF", "pdf", "pdf");

        try {
            List<Integer> pages = parsePageRange(pageRange, getPageCount(sourceFile.getFilePath()));
            byte[] splitBytes = extractPagesFromPdf(sourceFile.getFilePath(), pages);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_split.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(splitBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    // ==================== DELETE PDF PAGES ====================

    @Transactional
    public ConversionResponse deletePdfPages(UserFile sourceFile, User user, String pageRange) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "DELETE_PAGES", "pdf", "pdf");

        try {
            int totalPages = getPageCount(sourceFile.getFilePath());
            List<Integer> pagesToDelete = parsePageRange(pageRange, totalPages);

            // Create list of pages to keep
            List<Integer> pagesToKeep = new ArrayList<>();
            for (int i = 1; i <= totalPages; i++) {
                if (!pagesToDelete.contains(i)) {
                    pagesToKeep.add(i);
                }
            }

            if (pagesToKeep.isEmpty()) {
                throw new RuntimeException("Cannot delete all pages from PDF");
            }

            byte[] resultBytes = extractPagesFromPdf(sourceFile.getFilePath(), pagesToKeep);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_edited.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(resultBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    // ==================== EXTRACT PDF PAGES ====================

    @Transactional
    public ConversionResponse extractPdfPages(UserFile sourceFile, User user, String pageRange) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFile, "EXTRACT_PAGES", "pdf", "pdf");

        try {
            int totalPages = getPageCount(sourceFile.getFilePath());
            List<Integer> pages = parsePageRange(pageRange, totalPages);
            byte[] extractedBytes = extractPagesFromPdf(sourceFile.getFilePath(), pages);
            String outputFileName = sourceFile.getOriginalName().replaceAll("\\.pdf$", "_extracted.pdf");
            UserFile convertedFile = fileStorageService.storeConvertedFile(extractedBytes, outputFileName, "application/pdf", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] extractPagesFromPdf(String filePath, List<Integer> pages) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfReader reader = new PdfReader(filePath);
            PdfDocument sourcePdf = new PdfDocument(reader);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument newPdf = new PdfDocument(writer);

            int totalPages = sourcePdf.getNumberOfPages();
            for (int page : pages) {
                if (page > 0 && page <= totalPages) {
                    sourcePdf.copyPagesTo(page, page, newPdf);
                }
            }

            newPdf.close();
            sourcePdf.close();
            return baos.toByteArray();
        }
    }

    private int getPageCount(String filePath) throws Exception {
        try (PdfDocument pdf = new PdfDocument(new PdfReader(filePath))) {
            return pdf.getNumberOfPages();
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
        history.calculateCompressionRatio();
        historyRepository.save(history);

        return ConversionResponse.builder()
                .id(history.getId())
                .conversionType(history.getConversionType())
                .sourceFileName(history.getSourceFileName())
                .convertedFileName(convertedFile.getOriginalName())
                .sourceFileSize(history.getSourceFileSize())
                .convertedFileSize(convertedFile.getFileSize())
                .compressionRatio(history.getCompressionRatio())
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

    private ConversionResponse mapToConversionResponse(ConversionHistory h) {
        return ConversionResponse.builder()
                .id(h.getId())
                .conversionType(h.getConversionType())
                .sourceFileName(h.getSourceFileName())
                .convertedFileName(h.getConvertedFileName())
                .sourceFileSize(h.getSourceFileSize())
                .convertedFileSize(h.getConvertedFileSize())
                .compressionRatio(h.getCompressionRatio())
                .status(h.getStatus().name())
                .progress(h.getProgress())
                .downloadUrl(h.getConvertedFile() != null ? "/api/files/download/" + h.getConvertedFile().getId() : null)
                .convertedFileId(h.getConvertedFile() != null ? h.getConvertedFile().getId() : null)
                .startedAt(h.getStartedAt().format(FORMATTER))
                .completedAt(h.getCompletedAt() != null ? h.getCompletedAt().format(FORMATTER) : null)
                .processingTimeMs(h.getProcessingTimeMs())
                .errorMessage(h.getErrorMessage())
                .build();
    }

    private List<Integer> parsePageRange(String range, int maxPages) {
        List<Integer> pages = new ArrayList<>();
        if (range == null || range.isEmpty()) {
            pages.add(1);
            return pages;
        }

        String[] parts = range.split(",");
        for (String part : parts) {
            part = part.trim();
            if (part.contains("-")) {
                String[] rangeParts = part.split("-");
                int start = Integer.parseInt(rangeParts[0].trim());
                int end = Integer.parseInt(rangeParts[1].trim());
                start = Math.max(1, start);
                end = Math.min(maxPages, end);
                for (int i = start; i <= end; i++) {
                    pages.add(i);
                }
            } else {
                int page = Integer.parseInt(part);
                if (page >= 1 && page <= maxPages) {
                    pages.add(page);
                }
            }
        }

        return pages.stream().distinct().sorted().collect(Collectors.toList());
    }
}