package com.aegismy.javaweb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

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
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            return true;
        } catch (Exception e) {
            // Fallback untuk ujian localhost jika SMTP belum dikonfigurasi
            System.out.println("=== [AegisMY E-MAIL SERVICE FALLBACK] ===");
            System.out.println("Kepada: " + toEmail);
            System.out.println("Subjek: " + subject);
            System.out.println("Pautan: " + debugLink);
            System.out.println("Sebab SMTP gagal: " + e.getMessage());
            System.out.println("=========================================");
            return false;
        }
    }
}