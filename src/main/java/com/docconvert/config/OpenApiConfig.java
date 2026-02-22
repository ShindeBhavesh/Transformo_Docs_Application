package com.docconvert.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

@Configuration
public class OpenApiConfig {

    @Value("${server.port:8080}")
    private String serverPort;

    @Bean
    public OpenAPI customOpenAPI() {
        final String securitySchemeName = "bearerAuth";
        final String apiKeySchemeName = "apiKeyAuth";

        return new OpenAPI()
                .info(new Info()
                        .title("DocConvert API")
                        .description("""
                                A comprehensive document conversion and management API.
                                
                                ## Features
                                - **Document Conversion**: Convert between PDF, Word, Excel, PowerPoint, and images
                                - **PDF Operations**: Watermark, encrypt, compress, merge, split, rotate, and more
                                - **Image Operations**: Convert, compress, resize, crop, apply filters
                                - **OCR**: Extract text from images and scanned PDFs
                                - **QR/Barcode**: Generate and read QR codes and barcodes
                                - **File Management**: Upload, organize, share, and download files
                                - **Batch Processing**: Process multiple files at once
                                - **Webhooks**: Get notified of events in real-time
                                
                                ## Authentication
                                Use Bearer token (JWT) or API Key for authentication.
                                """)
                        .version("2.0.0")
                        .contact(new Contact()
                                .name("DocConvert Support")
                                .email("support@docconvert.com")
                                .url("https://docconvert.com/support"))
                        .license(new License()
                                .name("MIT License")
                                .url("https://opensource.org/licenses/MIT")))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:" + serverPort)
                                .description("Development Server"),
                        new Server()
                                .url("https://api.docconvert.com")
                                .description("Production Server")))
                .tags(Arrays.asList(
                        new Tag().name("Authentication").description("User authentication and authorization"),
                        new Tag().name("Files").description("File upload, download, and management"),
                        new Tag().name("Conversions").description("Document conversion operations"),
                        new Tag().name("PDF Operations").description("Advanced PDF manipulation"),
                        new Tag().name("Image Operations").description("Image processing and conversion"),
                        new Tag().name("OCR").description("Optical Character Recognition"),
                        new Tag().name("QR & Barcode").description("QR code and barcode generation/reading"),
                        new Tag().name("Folders").description("File organization with folders"),
                        new Tag().name("Tags").description("File tagging and labeling"),
                        new Tag().name("Sharing").description("File sharing and public links"),
                        new Tag().name("Batch").description("Batch processing operations"),
                        new Tag().name("Presets").description("Conversion presets management"),
                        new Tag().name("Queue").description("Conversion queue management"),
                        new Tag().name("Webhooks").description("Webhook configuration and delivery"),
                        new Tag().name("Notifications").description("User notifications"),
                        new Tag().name("Teams").description("Team and collaboration features"),
                        new Tag().name("API Keys").description("API key management"),
                        new Tag().name("Analytics").description("Usage analytics and reports"),
                        new Tag().name("User").description("User profile and settings"),
                        new Tag().name("Admin").description("Administrative operations")))
                .addSecurityItem(new SecurityRequirement()
                        .addList(securitySchemeName)
                        .addList(apiKeySchemeName))
                .components(new Components()
                        .addSecuritySchemes(securitySchemeName,
                                new SecurityScheme()
                                        .name(securitySchemeName)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Enter your JWT token obtained from /api/auth/login"))
                        .addSecuritySchemes(apiKeySchemeName,
                                new SecurityScheme()
                                        .name("X-API-Key")
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .description("Enter your API key")));
    }
}