package com.example.english_learning.service.other;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Value("${mail.webhook.url:}")
    private String mailWebhookUrl;

    @Value("${mail.webhook.secret:}")
    private String mailWebhookSecret;

    @Value("${resend.api.key:}")
    private String resendApiKey;

    @Value("${resend.from:onboarding@resend.dev}")
    private String resendFrom;

    public void sendOtp(String toEmail, String otp) {
        String subject = "Mã OTP xác nhận tài khoản";
        String text = "Mã OTP của bạn là: " + otp + "\nThời gian hiệu lực là 10 phút.";

        if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
            sendViaWebhook(toEmail, subject, text);
            return;
        }

        if (resendApiKey != null && !resendApiKey.isBlank()) {
            sendViaResend(toEmail, subject, text);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(text);
            mailSender.send(message);
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    private void sendViaWebhook(String toEmail, String subject, String text) {
        try {
            Map<String, String> payload = new HashMap<>();
            payload.put("to", toEmail);
            payload.put("subject", subject);
            payload.put("text", text);
            if (mailWebhookSecret != null && !mailWebhookSecret.isBlank()) {
                payload.put("secret", mailWebhookSecret);
            }

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(mailWebhookUrl.trim()))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RuntimeException("Webhook mail failed with status " + response.statusCode() + ": " + response.body());
            }
            if (response.body() == null || !response.body().contains("\"ok\":true")) {
                throw new RuntimeException("Webhook mail did not return ok=true (check Apps Script deploy/permissions): " + response.body());
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Gửi mail qua webhook thất bại: " + e.getMessage(), e);
        }
    }

    private void sendViaResend(String toEmail, String subject, String text) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("from", resendFrom);
            payload.put("to", new String[]{toEmail});
            payload.put("subject", subject);
            payload.put("text", text);

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RuntimeException("Resend failed with status " + response.statusCode() + ": " + response.body());
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Gửi mail qua Resend thất bại: " + e.getMessage(), e);
        }
    }
}
