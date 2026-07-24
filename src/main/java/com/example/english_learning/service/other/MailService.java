package com.example.english_learning.service.other;

import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;

    public void sendOtp(String toEmail, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(toEmail);
            message.setSubject("Mã OTP xác nhận quên mật khẩu");
            message.setText(
                    "Mã OTP của bạn là: " + otp +
                            "\nThời gian hiệu lực là 5 phút."
            );

            mailSender.send(message);
        } catch (Exception e) {
            e.printStackTrace();   // In ra lỗi thật
            throw e;
        }
    }
}
