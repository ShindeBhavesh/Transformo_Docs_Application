package com.docconvert.service;

import com.docconvert.dto.FileDTOs.ConversionResponse;
import com.docconvert.dto.ImageOperationDTOs.*;
import com.docconvert.entity.ConversionHistory;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.repository.ConversionHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.geometry.Positions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.*;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageOperationsService {

    private final FileStorageService fileStorageService;
    private final ConversionHistoryRepository historyRepository;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ==================== IMAGE FORMAT CONVERSION ====================

    @Transactional
    public ConversionResponse convertImageFormat(UserFile sourceFile, User user, ImageConvertRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String targetFormat = request.getTargetFormat().name().toLowerCase();
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_CONVERT",
                getFileExtension(sourceFile.getOriginalName()), targetFormat);

        try {
            byte[] result = convertImage(sourceFile.getFilePath(), request);
            String outputFileName = changeExtension(sourceFile.getOriginalName(), targetFormat);
            String mimeType = getMimeType(targetFormat);
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, mimeType, user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] convertImage(String filePath, ImageConvertRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        String format = request.getTargetFormat().name().toLowerCase();
        if (format.equals("jpg")) format = "jpeg";

        // Handle transparency for formats that don't support it
        if ((format.equals("jpeg") || format.equals("bmp")) && image.getColorModel().hasAlpha()) {
            BufferedImage newImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = newImage.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.drawImage(image, 0, 0, null);
            g.dispose();
            image = newImage;
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        float quality = request.getQuality() != null ? request.getQuality() / 100f : 0.9f;

        Thumbnails.of(image)
                .scale(1.0)
                .outputQuality(quality)
                .outputFormat(format)
                .toOutputStream(baos);

        return baos.toByteArray();
    }

    // ==================== IMAGE COMPRESSION ====================

    @Transactional
    public ConversionResponse compressImage(UserFile sourceFile, User user, ImageCompressRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_COMPRESS", extension, extension);

        try {
            byte[] result = compressImageFile(sourceFile.getFilePath(), request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_compressed");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] compressImageFile(String filePath, ImageCompressRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        int width = image.getWidth();
        int height = image.getHeight();

        // Resize if max dimensions specified
        if (request.getMaxWidth() != null || request.getMaxHeight() != null) {
            int maxW = request.getMaxWidth() != null ? request.getMaxWidth() : width;
            int maxH = request.getMaxHeight() != null ? request.getMaxHeight() : height;

            if (width > maxW || height > maxH) {
                double scale = Math.min((double) maxW / width, (double) maxH / height);
                width = (int) (width * scale);
                height = (int) (height * scale);
            }
        }

        float quality = request.getQuality() != null ? request.getQuality() / 100f : 0.8f;

        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        Thumbnails.of(image)
                .size(width, height)
                .keepAspectRatio(request.getPreserveAspectRatio() != null ? request.getPreserveAspectRatio() : true)
                .outputQuality(quality)
                .outputFormat("jpg")
                .toOutputStream(baos);

        return baos.toByteArray();
    }

    // ==================== IMAGE RESIZE ====================

    @Transactional
    public ConversionResponse resizeImage(UserFile sourceFile, User user, ImageResizeRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_RESIZE", extension, extension);

        try {
            byte[] result = resizeImageFile(sourceFile.getFilePath(), request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_resized");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] resizeImageFile(String filePath, ImageResizeRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        int targetWidth = request.getWidth() != null ? request.getWidth() : image.getWidth();
        int targetHeight = request.getHeight() != null ? request.getHeight() : image.getHeight();

        ResizeMode mode = request.getMode() != null ? request.getMode() : ResizeMode.FIT;

        BufferedImage resized;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        switch (mode) {
            case STRETCH:
                Thumbnails.of(image)
                        .forceSize(targetWidth, targetHeight)
                        .outputFormat(getFileExtension(filePath))
                        .toOutputStream(baos);
                break;

            case FILL:
                // Scale to fill, then crop
                double scaleW = (double) targetWidth / image.getWidth();
                double scaleH = (double) targetHeight / image.getHeight();
                double scale = Math.max(scaleW, scaleH);

                int scaledW = (int) (image.getWidth() * scale);
                int scaledH = (int) (image.getHeight() * scale);

                Thumbnails.of(image)
                        .size(scaledW, scaledH)
                        .crop(Positions.CENTER)
                        .outputFormat(getFileExtension(filePath))
                        .toOutputStream(baos);
                break;

            case CONTAIN:
                // Fit within bounds, add padding
                Color bgColor = parseColor(request.getBackgroundColor(), Color.WHITE);

                double containScale = Math.min((double) targetWidth / image.getWidth(),
                        (double) targetHeight / image.getHeight());
                int newW = (int) (image.getWidth() * containScale);
                int newH = (int) (image.getHeight() * containScale);

                BufferedImage contained = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = contained.createGraphics();
                g.setColor(bgColor);
                g.fillRect(0, 0, targetWidth, targetHeight);

                BufferedImage scaled = Thumbnails.of(image).size(newW, newH).asBufferedImage();
                int x = (targetWidth - newW) / 2;
                int y = (targetHeight - newH) / 2;
                g.drawImage(scaled, x, y, null);
                g.dispose();

                ImageIO.write(contained, getFileExtension(filePath), baos);
                break;

            case COVER:
            case FIT:
            default:
                Thumbnails.of(image)
                        .size(targetWidth, targetHeight)
                        .keepAspectRatio(true)
                        .outputFormat(getFileExtension(filePath))
                        .toOutputStream(baos);
                break;
        }

        return baos.toByteArray();
    }

    // ==================== IMAGE CROP ====================

    @Transactional
    public ConversionResponse cropImage(UserFile sourceFile, User user, ImageCropRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_CROP", extension, extension);

        try {
            byte[] result = cropImageFile(sourceFile.getFilePath(), request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_cropped");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] cropImageFile(String filePath, ImageCropRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        int x = Math.max(0, request.getX());
        int y = Math.max(0, request.getY());
        int width = Math.min(request.getWidth(), image.getWidth() - x);
        int height = Math.min(request.getHeight(), image.getHeight() - y);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        Thumbnails.of(image)
                .sourceRegion(x, y, width, height)
                .scale(1.0)
                .outputFormat(getFileExtension(filePath))
                .toOutputStream(baos);

        return baos.toByteArray();
    }

    // ==================== IMAGE ROTATE/FLIP ====================

    @Transactional
    public ConversionResponse rotateImage(UserFile sourceFile, User user, ImageRotateRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_ROTATE", extension, extension);

        try {
            byte[] result = rotateImageFile(sourceFile.getFilePath(), request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_rotated");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] rotateImageFile(String filePath, ImageRotateRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        BufferedImage result = image;

        // Rotate
        if (request.getDegrees() != null && request.getDegrees() != 0) {
            result = rotateImage(result, request.getDegrees(),
                    parseColor(request.getBackgroundColor(), Color.WHITE));
        }

        // Flip
        if (request.getFlip() != null && request.getFlip() && request.getFlipDirection() != null) {
            result = flipImage(result, request.getFlipDirection());
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(result, getFileExtension(filePath), baos);
        return baos.toByteArray();
    }

    private BufferedImage rotateImage(BufferedImage image, int degrees, Color bgColor) {
        double radians = Math.toRadians(degrees);
        double sin = Math.abs(Math.sin(radians));
        double cos = Math.abs(Math.cos(radians));

        int w = image.getWidth();
        int h = image.getHeight();

        int newW = (int) Math.floor(w * cos + h * sin);
        int newH = (int) Math.floor(h * cos + w * sin);

        BufferedImage rotated = new BufferedImage(newW, newH, image.getType());
        Graphics2D g = rotated.createGraphics();

        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(bgColor);
        g.fillRect(0, 0, newW, newH);

        AffineTransform at = new AffineTransform();
        at.translate((newW - w) / 2.0, (newH - h) / 2.0);
        at.rotate(radians, w / 2.0, h / 2.0);

        g.setTransform(at);
        g.drawImage(image, 0, 0, null);
        g.dispose();

        return rotated;
    }

    private BufferedImage flipImage(BufferedImage image, FlipDirection direction) {
        int w = image.getWidth();
        int h = image.getHeight();

        BufferedImage flipped = new BufferedImage(w, h, image.getType());
        Graphics2D g = flipped.createGraphics();

        switch (direction) {
            case HORIZONTAL:
                g.drawImage(image, w, 0, -w, h, null);
                break;
            case VERTICAL:
                g.drawImage(image, 0, h, w, -h, null);
                break;
            case BOTH:
                g.drawImage(image, w, h, -w, -h, null);
                break;
        }

        g.dispose();
        return flipped;
    }

    // ==================== IMAGE FILTERS ====================

    @Transactional
    public ConversionResponse applyFilter(UserFile sourceFile, User user, ImageFilterRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_FILTER", extension, extension);

        try {
            byte[] result = applyFilterToImage(sourceFile.getFilePath(), request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_" + request.getFilter().name().toLowerCase());
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] applyFilterToImage(String filePath, ImageFilterRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(filePath));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        float intensity = request.getIntensity() != null ? request.getIntensity() : 1.0f;
        BufferedImage result;

        switch (request.getFilter()) {
            case GRAYSCALE:
                result = applyGrayscale(image);
                break;
            case SEPIA:
                result = applySepia(image, intensity);
                break;
            case INVERT:
                result = applyInvert(image);
                break;
            case BLUR:
                result = applyBlur(image, intensity);
                break;
            case SHARPEN:
                result = applySharpen(image, intensity);
                break;
            case BRIGHTNESS:
                result = adjustBrightness(image, intensity);
                break;
            case CONTRAST:
                result = adjustContrast(image, intensity);
                break;
            case SATURATION:
                result = adjustSaturation(image, intensity);
                break;
            case EMBOSS:
                result = applyEmboss(image);
                break;
            case EDGE_DETECT:
                result = applyEdgeDetection(image);
                break;
            default:
                result = image;
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(result, getFileExtension(filePath), baos);
        return baos.toByteArray();
    }

    private BufferedImage applyGrayscale(BufferedImage image) {
        BufferedImage gray = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int grayValue = (int) (0.299 * r + 0.587 * g + 0.114 * b);
                int grayRgb = (grayValue << 16) | (grayValue << 8) | grayValue;
                gray.setRGB(x, y, grayRgb);
            }
        }

        return gray;
    }

    private BufferedImage applySepia(BufferedImage image, float intensity) {
        BufferedImage sepia = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                int tr = (int) Math.min(255, (0.393 * r + 0.769 * g + 0.189 * b) * intensity + r * (1 - intensity));
                int tg = (int) Math.min(255, (0.349 * r + 0.686 * g + 0.168 * b) * intensity + g * (1 - intensity));
                int tb = (int) Math.min(255, (0.272 * r + 0.534 * g + 0.131 * b) * intensity + b * (1 - intensity));

                sepia.setRGB(x, y, (tr << 16) | (tg << 8) | tb);
            }
        }

        return sepia;
    }

    private BufferedImage applyInvert(BufferedImage image) {
        BufferedImage inverted = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = 255 - ((rgb >> 16) & 0xFF);
                int g = 255 - ((rgb >> 8) & 0xFF);
                int b = 255 - (rgb & 0xFF);
                inverted.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }

        return inverted;
    }

    private BufferedImage applyBlur(BufferedImage image, float intensity) {
        int radius = (int) (intensity * 5) + 1;
        float[] matrix = new float[radius * radius];
        float value = 1.0f / (radius * radius);
        for (int i = 0; i < matrix.length; i++) {
            matrix[i] = value;
        }

        BufferedImageOp op = new ConvolveOp(new Kernel(radius, radius, matrix),
                ConvolveOp.EDGE_NO_OP, null);
        return op.filter(image, null);
    }

    private BufferedImage applySharpen(BufferedImage image, float intensity) {
        float[] sharpenMatrix = {
                0, -intensity, 0,
                -intensity, 1 + 4 * intensity, -intensity,
                0, -intensity, 0
        };

        BufferedImageOp op = new ConvolveOp(new Kernel(3, 3, sharpenMatrix),
                ConvolveOp.EDGE_NO_OP, null);
        return op.filter(image, null);
    }

    private BufferedImage adjustBrightness(BufferedImage image, float factor) {
        RescaleOp op = new RescaleOp(factor, 0, null);
        return op.filter(image, null);
    }

    private BufferedImage adjustContrast(BufferedImage image, float factor) {
        float offset = 128 * (1 - factor);
        RescaleOp op = new RescaleOp(factor, offset, null);
        return op.filter(image, null);
    }

    private BufferedImage adjustSaturation(BufferedImage image, float factor) {
        BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                float gray = 0.299f * r + 0.587f * g + 0.114f * b;

                int nr = (int) Math.min(255, Math.max(0, gray + factor * (r - gray)));
                int ng = (int) Math.min(255, Math.max(0, gray + factor * (g - gray)));
                int nb = (int) Math.min(255, Math.max(0, gray + factor * (b - gray)));

                result.setRGB(x, y, (nr << 16) | (ng << 8) | nb);
            }
        }

        return result;
    }

    private BufferedImage applyEmboss(BufferedImage image) {
        float[] embossMatrix = {
                -2, -1, 0,
                -1, 1, 1,
                0, 1, 2
        };

        BufferedImageOp op = new ConvolveOp(new Kernel(3, 3, embossMatrix),
                ConvolveOp.EDGE_NO_OP, null);
        return op.filter(image, null);
    }

    private BufferedImage applyEdgeDetection(BufferedImage image) {
        // Convert to grayscale first
        BufferedImage gray = applyGrayscale(image);

        float[] edgeMatrix = {
                -1, -1, -1,
                -1, 8, -1,
                -1, -1, -1
        };

        BufferedImageOp op = new ConvolveOp(new Kernel(3, 3, edgeMatrix),
                ConvolveOp.EDGE_NO_OP, null);
        return op.filter(gray, null);
    }

    // ==================== IMAGE WATERMARK ====================

    @Transactional
    public ConversionResponse addWatermark(UserFile sourceFile, User user, ImageWatermarkRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        String extension = getFileExtension(sourceFile.getOriginalName());
        ConversionHistory history = createHistory(user, sourceFile, "IMAGE_WATERMARK", extension, extension);

        try {
            byte[] result = addWatermarkToImage(sourceFile, user, request);
            String outputFileName = addSuffix(sourceFile.getOriginalName(), "_watermarked");
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, sourceFile.getMimeType(), user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] addWatermarkToImage(UserFile sourceFile, User user, ImageWatermarkRequest request) throws Exception {
        BufferedImage image = ImageIO.read(new File(sourceFile.getFilePath()));
        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        float opacity = request.getOpacity() != null ? request.getOpacity() : 0.5f;
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));

        int[] position = calculatePosition(request.getPosition(), image.getWidth(), image.getHeight(),
                request.getMarginX() != null ? request.getMarginX() : 20,
                request.getMarginY() != null ? request.getMarginY() : 20,
                100, 30); // Approximate watermark size

        if (request.getType() == WatermarkType.TEXT) {
            int fontSize = request.getFontSize() != null ? request.getFontSize() : 24;
            String fontName = request.getFontName() != null ? request.getFontName() : "Arial";
            Color color = parseColor(request.getFontColor(), Color.WHITE);

            Font font = new Font(fontName, Font.BOLD, fontSize);
            g.setFont(font);
            g.setColor(color);

            if (request.getRotation() != null && request.getRotation() != 0) {
                g.rotate(Math.toRadians(request.getRotation()), position[0], position[1]);
            }

            g.drawString(request.getText(), position[0], position[1]);
        } else if (request.getType() == WatermarkType.IMAGE && request.getWatermarkImageId() != null) {
            UserFile watermarkFile = fileStorageService.getFileById(request.getWatermarkImageId());
            BufferedImage watermark = ImageIO.read(new File(watermarkFile.getFilePath()));

            if (request.getScale() != null && request.getScale() != 1.0f) {
                int newW = (int) (watermark.getWidth() * request.getScale());
                int newH = (int) (watermark.getHeight() * request.getScale());
                watermark = Thumbnails.of(watermark).size(newW, newH).asBufferedImage();
            }

            if (request.getRotation() != null && request.getRotation() != 0) {
                watermark = rotateImage(watermark, request.getRotation(), new Color(0, 0, 0, 0));
            }

            g.drawImage(watermark, position[0], position[1], null);
        }

        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, getFileExtension(sourceFile.getOriginalName()), baos);
        return baos.toByteArray();
    }

    // ==================== IMAGE INFO ====================

    public ImageInfoResponse getImageInfo(UserFile sourceFile) throws Exception {
        File file = new File(sourceFile.getFilePath());
        BufferedImage image = ImageIO.read(file);

        if (image == null) {
            throw new RuntimeException("Could not read image file");
        }

        String format = getFileExtension(sourceFile.getOriginalName()).toUpperCase();
        boolean hasAlpha = image.getColorModel().hasAlpha();
        int bitDepth = image.getColorModel().getPixelSize();

        String colorSpace;
        int colorType = image.getType();
        if (colorType == BufferedImage.TYPE_BYTE_GRAY || colorType == BufferedImage.TYPE_USHORT_GRAY) {
            colorSpace = "Grayscale";
        } else if (hasAlpha) {
            colorSpace = "RGBA";
        } else {
            colorSpace = "RGB";
        }

        return ImageInfoResponse.builder()
                .fileId(sourceFile.getId())
                .fileName(sourceFile.getOriginalName())
                .fileSize(sourceFile.getFileSize())
                .format(format)
                .width(image.getWidth())
                .height(image.getHeight())
                .colorSpace(colorSpace)
                .bitDepth(bitDepth)
                .hasAlpha(hasAlpha)
                .isAnimated(false)
                .frameCount(1)
                .build();
    }

    // ==================== CREATE IMAGE COLLAGE ====================

    @Transactional
    public ConversionResponse createCollage(List<UserFile> sourceFiles, User user, ImageCollageRequest request) throws Exception {
        long startTime = System.currentTimeMillis();
        ConversionHistory history = createHistory(user, sourceFiles.get(0), "IMAGE_COLLAGE", "multiple", "jpg");

        try {
            byte[] result = createImageCollage(sourceFiles, request);
            String outputFileName = "collage_" + System.currentTimeMillis() + ".jpg";
            UserFile convertedFile = fileStorageService.storeConvertedFile(result, outputFileName, "image/jpeg", user);

            long processingTime = System.currentTimeMillis() - startTime;
            return completeConversion(history, convertedFile, processingTime);
        } catch (Exception e) {
            failConversion(history, e.getMessage());
            throw e;
        }
    }

    private byte[] createImageCollage(List<UserFile> files, ImageCollageRequest request) throws Exception {
        int cols = request.getColumns() != null ? request.getColumns() : 2;
        int rows = request.getRows() != null ? request.getRows() : (int) Math.ceil((double) files.size() / cols);
        int spacing = request.getSpacing() != null ? request.getSpacing() : 10;
        Color bgColor = parseColor(request.getBackgroundColor(), Color.WHITE);

        int cellWidth = request.getWidth() != null ? request.getWidth() / cols : 300;
        int cellHeight = request.getHeight() != null ? request.getHeight() / rows : 300;

        int totalWidth = cols * cellWidth + (cols + 1) * spacing;
        int totalHeight = rows * cellHeight + (rows + 1) * spacing;

        BufferedImage collage = new BufferedImage(totalWidth, totalHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = collage.createGraphics();
        g.setColor(bgColor);
        g.fillRect(0, 0, totalWidth, totalHeight);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        int index = 0;
        for (int row = 0; row < rows && index < files.size(); row++) {
            for (int col = 0; col < cols && index < files.size(); col++) {
                BufferedImage img = ImageIO.read(new File(files.get(index).getFilePath()));
                if (img != null) {
                    BufferedImage scaled = Thumbnails.of(img)
                            .size(cellWidth, cellHeight)
                            .keepAspectRatio(true)
                            .asBufferedImage();

                    int x = spacing + col * (cellWidth + spacing) + (cellWidth - scaled.getWidth()) / 2;
                    int y = spacing + row * (cellHeight + spacing) + (cellHeight - scaled.getHeight()) / 2;

                    g.drawImage(scaled, x, y, null);
                }
                index++;
            }
        }

        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Thumbnails.of(collage)
                .scale(1.0)
                .outputQuality(0.9)
                .outputFormat("jpg")
                .toOutputStream(baos);
        return baos.toByteArray();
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
        historyRepository.save(history);

        return ConversionResponse.builder()
                .id(history.getId())
                .conversionType(history.getConversionType())
                .sourceFileName(history.getSourceFileName())
                .convertedFileName(convertedFile.getOriginalName())
                .sourceFileSize(history.getSourceFileSize())
                .convertedFileSize(convertedFile.getFileSize())
                .status("COMPLETED")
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

    private String getFileExtension(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        return lastDot > 0 ? fileName.substring(lastDot + 1).toLowerCase() : "jpg";
    }

    private String changeExtension(String fileName, String newExt) {
        int lastDot = fileName.lastIndexOf('.');
        if (lastDot > 0) {
            return fileName.substring(0, lastDot + 1) + newExt;
        }
        return fileName + "." + newExt;
    }

    private String addSuffix(String fileName, String suffix) {
        int lastDot = fileName.lastIndexOf('.');
        if (lastDot > 0) {
            return fileName.substring(0, lastDot) + suffix + fileName.substring(lastDot);
        }
        return fileName + suffix;
    }

    private String getMimeType(String format) {
        return switch (format.toLowerCase()) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "bmp" -> "image/bmp";
            case "webp" -> "image/webp";
            case "tiff", "tif" -> "image/tiff";
            default -> "image/jpeg";
        };
    }

    private Color parseColor(String colorStr, Color defaultColor) {
        if (colorStr == null || colorStr.isEmpty()) {
            return defaultColor;
        }
        try {
            colorStr = colorStr.replace("#", "");
            int r = Integer.parseInt(colorStr.substring(0, 2), 16);
            int g = Integer.parseInt(colorStr.substring(2, 4), 16);
            int b = Integer.parseInt(colorStr.substring(4, 6), 16);
            return new Color(r, g, b);
        } catch (Exception e) {
            return defaultColor;
        }
    }

    private int[] calculatePosition(Position position, int imgWidth, int imgHeight, int marginX, int marginY, int wmWidth, int wmHeight) {
        if (position == null) position = Position.CENTER;

        int x, y;
        switch (position) {
            case TOP_LEFT:
                x = marginX;
                y = marginY + wmHeight;
                break;
            case TOP_RIGHT:
                x = imgWidth - wmWidth - marginX;
                y = marginY + wmHeight;
                break;
            case BOTTOM_LEFT:
                x = marginX;
                y = imgHeight - marginY;
                break;
            case BOTTOM_RIGHT:
                x = imgWidth - wmWidth - marginX;
                y = imgHeight - marginY;
                break;
            case TOP_CENTER:
                x = (imgWidth - wmWidth) / 2;
                y = marginY + wmHeight;
                break;
            case BOTTOM_CENTER:
                x = (imgWidth - wmWidth) / 2;
                y = imgHeight - marginY;
                break;
            case LEFT_CENTER:
                x = marginX;
                y = imgHeight / 2;
                break;
            case RIGHT_CENTER:
                x = imgWidth - wmWidth - marginX;
                y = imgHeight / 2;
                break;
            case CENTER:
            default:
                x = (imgWidth - wmWidth) / 2;
                y = imgHeight / 2;
                break;
        }
        return new int[]{x, y};
    }
}