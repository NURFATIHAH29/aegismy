package com.aegismy.javaweb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Service
public class EmailService {

    @Value("${brevo.api.key:}")
    private String brevoApiKey;

    @Value("${brevo.sender.email:aegismy.noreply@gmail.com}")
    private String senderEmail;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    public boolean sendVerificationEmail(String toEmail, String token) {
        String link = baseUrl + "/verify?token=" + token;
        String subject = "AegisMY — Sahkan Akaun Anda";
        String body = "Salam,\n\n"
                + "Sila klik pautan berikut untuk mengaktifkan akaun AegisMY anda (sah selama 24 jam):\n"
                + link + "\n\n"
                + "Jika anda tidak mendaftar akaun ini, sila abaikan e-mel ini.";

        return sendEmail(toEmail, subject, body, link);
    }

    public boolean sendPasswordResetEmail(String toEmail, String token) {
        String link = baseUrl + "/reset-password?token=" + token;
        String subject = "AegisMY — Set Semula Kata Laluan";
        String body = "Salam,\n\n"
                + "Kami menerima permintaan untuk set semula kata laluan akaun AegisMY anda.\n"
                + "Klik pautan berikut (sah selama 1 jam):\n"
                + link + "\n\n"
                + "Jika anda tidak membuat permintaan ini, sila abaikan e-mel ini.";

        return sendEmail(toEmail, subject, body, link);
    }

    private boolean sendEmail(String toEmail, String subject, String body, String debugLink) {
        if (brevoApiKey == null || brevoApiKey.isBlank()) {
            printFallback(toEmail, subject, debugLink, "BREVO_API_KEY belum ditetapkan");
            return false;
        }

        try {
            String escapedSubject = escapeJson(subject);
            String escapedHtml = escapeJson(body.replace("\n", "<br>"));

            String jsonBody = """
                {
                  "sender": { "name": "AegisMY", "email": "%s" },
                  "to": [{ "email": "%s" }],
                  "subject": "%s",
                  "htmlContent": "%s"
                }
                """.formatted(escapeJson(senderEmail), escapeJson(toEmail), escapedSubject, escapedHtml);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .header("api-key", brevoApiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return true;
            } else {
                printFallback(toEmail, subject, debugLink, "Brevo API error (" + response.statusCode() + "): " + response.body());
                return false;
            }
        } catch (Exception e) {
            printFallback(toEmail, subject, debugLink, e.getMessage());
            return false;
        }
    }

    private String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\r", "")
                    .replace("\n", "\\n");
    }

    private void printFallback(String toEmail, String subject, String debugLink, String reason) {
        System.out.println("=== [AegisMY E-MAIL SERVICE FALLBACK] ===");
        System.out.println("Kepada: " + toEmail);
        System.out.println("Subjek: " + subject);
        System.out.println("Pautan: " + debugLink);
        System.out.println("Sebab gagal: " + reason);
        System.out.println("=========================================");
    }
}