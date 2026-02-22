package com.docconvert.service;

import com.docconvert.dto.QrBarcodeDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class QrBarcodeService {

    private final FileStorageService fileStorageService;

    // ==================== QR CODE GENERATION ====================

    public QrBarcodeResponse generateQrCode(User user, QrCodeRequest request) throws Exception {
        String content = buildQrContent(request);
        int size = request.getSize() != null ? request.getSize() : 300;

        BufferedImage qrImage = createQrCode(content, size, request);

        // Add logo if provided
        if (request.getLogoImage() != null && request.getLogoImage().length > 0) {
            qrImage = addLogoToQr(qrImage, request.getLogoImage(),
                    request.getLogoSize() != null ? request.getLogoSize() : size / 5);
        }

        String format = request.getFormat() != null ? request.getFormat().toLowerCase() : "png";
        byte[] imageBytes = imageToBytes(qrImage, format);

        // Store as file
        String fileName = "qrcode_" + System.currentTimeMillis() + "." + format;
        UserFile savedFile = fileStorageService.storeConvertedFile(imageBytes, fileName, "image/" + format, user);

        return QrBarcodeResponse.builder()
                .format("QR_CODE")
                .content(content)
                .imageBase64(Base64.getEncoder().encodeToString(imageBytes))
                .imageUrl("/api/files/download/" + savedFile.getId())
                .width(size)
                .height(size)
                .fileId(savedFile.getId())
                .build();
    }

    private String buildQrContent(QrCodeRequest request) {
        if (request.getContent() != null && !request.getContent().isEmpty()) {
            return request.getContent();
        }

        QrContentType type = request.getContentType();
        if (type == null) type = QrContentType.TEXT;

        return switch (type) {
            case URL -> request.getUrl();

            case VCARD -> buildVCard(request);

            case WIFI -> String.format("WIFI:T:%s;S:%s;P:%s;H:%s;;",
                    request.getWifiEncryption() != null ? request.getWifiEncryption().name() : "WPA",
                    request.getSsid(),
                    request.getWifiPassword(),
                    request.getHidden() != null && request.getHidden() ? "true" : "false");

            case EMAIL -> String.format("mailto:%s?subject=%s&body=%s",
                    request.getEmailTo() != null ? request.getEmailTo() : "",
                    request.getEmailSubject() != null ? request.getEmailSubject() : "",
                    request.getEmailBody() != null ? request.getEmailBody() : "");

            case SMS -> String.format("smsto:%s:%s",
                    request.getSmsPhone() != null ? request.getSmsPhone() : "",
                    request.getSmsMessage() != null ? request.getSmsMessage() : "");

            case PHONE -> "tel:" + (request.getPhone() != null ? request.getPhone() : "");

            case GEO -> String.format("geo:%f,%f",
                    request.getLatitude() != null ? request.getLatitude() : 0,
                    request.getLongitude() != null ? request.getLongitude() : 0);

            case EVENT -> buildVEvent(request);

            default -> request.getContent() != null ? request.getContent() : "";
        };
    }

    private String buildVCard(QrCodeRequest request) {
        StringBuilder vcard = new StringBuilder();
        vcard.append("BEGIN:VCARD\n");
        vcard.append("VERSION:3.0\n");

        if (request.getFirstName() != null || request.getLastName() != null) {
            vcard.append("N:").append(request.getLastName() != null ? request.getLastName() : "")
                    .append(";").append(request.getFirstName() != null ? request.getFirstName() : "").append(";;;\n");
            vcard.append("FN:").append(request.getFirstName() != null ? request.getFirstName() + " " : "")
                    .append(request.getLastName() != null ? request.getLastName() : "").append("\n");
        }
        if (request.getOrganization() != null) {
            vcard.append("ORG:").append(request.getOrganization()).append("\n");
        }
        if (request.getTitle() != null) {
            vcard.append("TITLE:").append(request.getTitle()).append("\n");
        }
        if (request.getPhone() != null) {
            vcard.append("TEL:").append(request.getPhone()).append("\n");
        }
        if (request.getEmail() != null) {
            vcard.append("EMAIL:").append(request.getEmail()).append("\n");
        }
        if (request.getAddress() != null) {
            vcard.append("ADR:;;").append(request.getAddress()).append(";;;;\n");
        }
        if (request.getWebsite() != null) {
            vcard.append("URL:").append(request.getWebsite()).append("\n");
        }

        vcard.append("END:VCARD");
        return vcard.toString();
    }

    private String buildVEvent(QrCodeRequest request) {
        StringBuilder vevent = new StringBuilder();
        vevent.append("BEGIN:VEVENT\n");

        if (request.getEventTitle() != null) {
            vevent.append("SUMMARY:").append(request.getEventTitle()).append("\n");
        }
        if (request.getEventLocation() != null) {
            vevent.append("LOCATION:").append(request.getEventLocation()).append("\n");
        }
        if (request.getEventStart() != null) {
            vevent.append("DTSTART:").append(request.getEventStart().replace("-", "").replace(":", "")).append("\n");
        }
        if (request.getEventEnd() != null) {
            vevent.append("DTEND:").append(request.getEventEnd().replace("-", "").replace(":", "")).append("\n");
        }
        if (request.getEventDescription() != null) {
            vevent.append("DESCRIPTION:").append(request.getEventDescription()).append("\n");
        }

        vevent.append("END:VEVENT");
        return vevent.toString();
    }

    private BufferedImage createQrCode(String content, int size, QrCodeRequest request) throws Exception {
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, request.getMargin() != null ? request.getMargin() : 2);

        ErrorCorrectionLevel ecLevel = ErrorCorrectionLevel.M;
        if (request.getErrorCorrection() != null) {
            ecLevel = switch (request.getErrorCorrection()) {
                case L -> ErrorCorrectionLevel.L;
                case Q -> ErrorCorrectionLevel.Q;
                case H -> ErrorCorrectionLevel.H;
                default -> ErrorCorrectionLevel.M;
            };
        }
        hints.put(EncodeHintType.ERROR_CORRECTION, ecLevel);

        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size, hints);

        int foregroundColor = parseColorToInt(request.getForegroundColor(), 0xFF000000);
        int backgroundColor = parseColorToInt(request.getBackgroundColor(), 0xFFFFFFFF);

        MatrixToImageConfig config = new MatrixToImageConfig(foregroundColor, backgroundColor);
        return MatrixToImageWriter.toBufferedImage(bitMatrix, config);
    }

    private BufferedImage addLogoToQr(BufferedImage qrImage, byte[] logoData, int logoSize) throws Exception {
        BufferedImage logo = ImageIO.read(new ByteArrayInputStream(logoData));

        // Resize logo
        BufferedImage resizedLogo = new BufferedImage(logoSize, logoSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = resizedLogo.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(logo, 0, 0, logoSize, logoSize, null);
        g.dispose();

        // Draw logo in center
        int x = (qrImage.getWidth() - logoSize) / 2;
        int y = (qrImage.getHeight() - logoSize) / 2;

        Graphics2D qrGraphics = qrImage.createGraphics();

        // White background for logo
        qrGraphics.setColor(Color.WHITE);
        qrGraphics.fillRect(x - 5, y - 5, logoSize + 10, logoSize + 10);

        qrGraphics.drawImage(resizedLogo, x, y, null);
        qrGraphics.dispose();

        return qrImage;
    }

    // ==================== BARCODE GENERATION ====================

    public QrBarcodeResponse generateBarcode(User user, BarcodeRequest request) throws Exception {
        BarcodeFormat zxingFormat = mapBarcodeFormat(request.getFormat());

        int width = request.getWidth() != null ? request.getWidth() : 300;
        int height = request.getHeight() != null ? request.getHeight() : 100;

        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, request.getMargin() != null ? request.getMargin() : 10);

        MultiFormatWriter writer = new MultiFormatWriter();
        BitMatrix bitMatrix = writer.encode(request.getContent(), zxingFormat, width, height, hints);

        int foregroundColor = parseColorToInt(request.getForegroundColor(), 0xFF000000);
        int backgroundColor = parseColorToInt(request.getBackgroundColor(), 0xFFFFFFFF);

        MatrixToImageConfig config = new MatrixToImageConfig(foregroundColor, backgroundColor);
        BufferedImage barcodeImage = MatrixToImageWriter.toBufferedImage(bitMatrix, config);

        // Add text below barcode if requested
        if (request.getShowText() != null && request.getShowText()) {
            barcodeImage = addTextToBarcode(barcodeImage, request.getContent(),
                    request.getFontSize() != null ? request.getFontSize() : 14);
        }

        String format = request.getImageFormat() != null ? request.getImageFormat().toLowerCase() : "png";
        byte[] imageBytes = imageToBytes(barcodeImage, format);

        String fileName = "barcode_" + System.currentTimeMillis() + "." + format;
        UserFile savedFile = fileStorageService.storeConvertedFile(imageBytes, fileName, "image/" + format, user);

        return QrBarcodeResponse.builder()
                .format(request.getFormat().name())
                .content(request.getContent())
                .imageBase64(Base64.getEncoder().encodeToString(imageBytes))
                .imageUrl("/api/files/download/" + savedFile.getId())
                .width(barcodeImage.getWidth())
                .height(barcodeImage.getHeight())
                .fileId(savedFile.getId())
                .build();
    }

    private BarcodeFormat mapBarcodeFormat(com.docconvert.dto.QrBarcodeDTOs.BarcodeFormat format) {
        return switch (format) {
            case CODE_128 -> BarcodeFormat.CODE_128;
            case CODE_39 -> BarcodeFormat.CODE_39;
            case CODE_93 -> BarcodeFormat.CODE_93;
            case EAN_13 -> BarcodeFormat.EAN_13;
            case EAN_8 -> BarcodeFormat.EAN_8;
            case UPC_A -> BarcodeFormat.UPC_A;
            case UPC_E -> BarcodeFormat.UPC_E;
            case ITF -> BarcodeFormat.ITF;
            case CODABAR -> BarcodeFormat.CODABAR;
            case PDF_417 -> BarcodeFormat.PDF_417;
            case DATA_MATRIX -> BarcodeFormat.DATA_MATRIX;
            case AZTEC -> BarcodeFormat.AZTEC;
            case QR_CODE -> BarcodeFormat.QR_CODE;
        };
    }

    private BufferedImage addTextToBarcode(BufferedImage barcode, String text, int fontSize) {
        int textHeight = fontSize + 10;
        BufferedImage withText = new BufferedImage(barcode.getWidth(), barcode.getHeight() + textHeight, BufferedImage.TYPE_INT_RGB);

        Graphics2D g = withText.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, withText.getWidth(), withText.getHeight());
        g.drawImage(barcode, 0, 0, null);

        g.setColor(Color.BLACK);
        g.setFont(new Font("Monospaced", Font.PLAIN, fontSize));
        FontMetrics fm = g.getFontMetrics();
        int textWidth = fm.stringWidth(text);
        int x = (withText.getWidth() - textWidth) / 2;
        int y = barcode.getHeight() + fontSize;
        g.drawString(text, x, y);
        g.dispose();

        return withText;
    }

    // ==================== QR/BARCODE READING ====================

    public DecodeResponse decodeQrBarcode(UserFile sourceFile, DecodeRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(sourceFile.getFilePath()));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        LuminanceSource source = new BufferedImageLuminanceSource(image);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));

        Map<DecodeHintType, Object> hints = new HashMap<>();
        hints.put(DecodeHintType.TRY_HARDER, request.getTryHarder() != null ? request.getTryHarder() : true);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, Arrays.asList(
                BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39,
                BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A,
                BarcodeFormat.PDF_417, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC
        ));

        MultiFormatReader reader = new MultiFormatReader();
        Result result = reader.decode(bitmap, hints);

        String content = result.getText();
        QrContentType contentType = detectContentType(content);
        Map<String, String> parsedContent = parseContent(content, contentType);

        return DecodeResponse.builder()
                .format(result.getBarcodeFormat().name())
                .content(content)
                .contentType(contentType)
                .parsedContent(parsedContent)
                .rawContent(content)
                .numBits(result.getNumBits())
                .build();
    }

    private QrContentType detectContentType(String content) {
        if (content == null) return QrContentType.TEXT;

        content = content.trim();

        if (content.startsWith("http://") || content.startsWith("https://")) {
            return QrContentType.URL;
        } else if (content.startsWith("BEGIN:VCARD")) {
            return QrContentType.VCARD;
        } else if (content.startsWith("WIFI:")) {
            return QrContentType.WIFI;
        } else if (content.startsWith("mailto:")) {
            return QrContentType.EMAIL;
        } else if (content.startsWith("smsto:") || content.startsWith("sms:")) {
            return QrContentType.SMS;
        } else if (content.startsWith("tel:")) {
            return QrContentType.PHONE;
        } else if (content.startsWith("geo:")) {
            return QrContentType.GEO;
        } else if (content.startsWith("BEGIN:VEVENT")) {
            return QrContentType.EVENT;
        }

        return QrContentType.TEXT;
    }

    private Map<String, String> parseContent(String content, QrContentType type) {
        Map<String, String> parsed = new HashMap<>();

        switch (type) {
            case WIFI:
                // Parse WIFI:T:WPA;S:ssid;P:password;H:false;;
                if (content.startsWith("WIFI:")) {
                    String[] parts = content.substring(5).split(";");
                    for (String part : parts) {
                        if (part.startsWith("T:")) parsed.put("encryption", part.substring(2));
                        if (part.startsWith("S:")) parsed.put("ssid", part.substring(2));
                        if (part.startsWith("P:")) parsed.put("password", part.substring(2));
                        if (part.startsWith("H:")) parsed.put("hidden", part.substring(2));
                    }
                }
                break;
            case VCARD:
                // Parse vCard fields
                String[] lines = content.split("\n");
                for (String line : lines) {
                    if (line.startsWith("FN:")) parsed.put("name", line.substring(3));
                    if (line.startsWith("TEL:")) parsed.put("phone", line.substring(4));
                    if (line.startsWith("EMAIL:")) parsed.put("email", line.substring(6));
                    if (line.startsWith("ORG:")) parsed.put("organization", line.substring(4));
                    if (line.startsWith("TITLE:")) parsed.put("title", line.substring(6));
                    if (line.startsWith("URL:")) parsed.put("website", line.substring(4));
                }
                break;
            case GEO:
                if (content.startsWith("geo:")) {
                    String[] coords = content.substring(4).split(",");
                    if (coords.length >= 2) {
                        parsed.put("latitude", coords[0]);
                        parsed.put("longitude", coords[1]);
                    }
                }
                break;
            default:
                parsed.put("content", content);
        }

        return parsed;
    }

    // ==================== BULK QR GENERATION ====================

    public byte[] generateBulkQrCodes(User user, BulkQrRequest request) throws Exception {
        List<byte[]> images = new ArrayList<>();

        for (String content : request.getContents()) {
            QrCodeRequest qrRequest = QrCodeRequest.builder()
                    .contentType(request.getContentType())
                    .content(content)
                    .size(request.getSize() != null ? request.getSize() : 300)
                    .foregroundColor(request.getForegroundColor())
                    .backgroundColor(request.getBackgroundColor())
                    .errorCorrection(request.getErrorCorrection())
                    .format(request.getFormat())
                    .build();

            BufferedImage qrImage = createQrCode(content, qrRequest.getSize(), qrRequest);
            images.add(imageToBytes(qrImage, request.getFormat() != null ? request.getFormat() : "png"));
        }

        // Create ZIP file
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            int index = 1;
            for (byte[] imageData : images) {
                String entryName = String.format("qrcode_%03d.%s", index++,
                        request.getFormat() != null ? request.getFormat() : "png");
                java.util.zip.ZipEntry entry = new java.util.zip.ZipEntry(entryName);
                zos.putNextEntry(entry);
                zos.write(imageData);
                zos.closeEntry();
            }
        }

        return baos.toByteArray();
    }

    // ==================== HELPER METHODS ====================

    private byte[] imageToBytes(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, format, baos);
        return baos.toByteArray();
    }

    private int parseColorToInt(String colorStr, int defaultColor) {
        if (colorStr == null || colorStr.isEmpty()) {
            return defaultColor;
        }
        try {
            colorStr = colorStr.replace("#", "");
            if (colorStr.length() == 6) {
                return 0xFF000000 | Integer.parseInt(colorStr, 16);
            } else if (colorStr.length() == 8) {
                return (int) Long.parseLong(colorStr, 16);
            }
        } catch (Exception e) {
            log.warn("Could not parse color: {}", colorStr);
        }
        return defaultColor;
    }
}