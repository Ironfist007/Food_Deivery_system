package com.fooddelivery.notificationservice.service;

import com.fooddelivery.notificationservice.entity.Notification;
import com.fooddelivery.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final JavaMailSender mailSender;

    public void sendEmail(Long userId, Long orderId, String toEmail, String subject, String body) {
        Notification notification = Notification.builder()
                .userId(userId)
                .orderId(orderId)
                .type(Notification.NotificationType.EMAIL)
                .subject(subject)
                .message(body)
                .status(Notification.NotificationStatus.PENDING)
                .build();

        notification = notificationRepository.save(notification);

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);

            notification.setStatus(Notification.NotificationStatus.SENT);
            notification.setSentAt(LocalDateTime.now());
            log.info("Email sent to {} for orderId={}", toEmail, orderId);
        } catch (Exception e) {
            notification.setStatus(Notification.NotificationStatus.FAILED);
            log.warn("Failed to send email to {}: {} — notification saved to DB", toEmail, e.getMessage());
        }

        notificationRepository.save(notification);
    }

    public void sendSms(Long userId, Long orderId, String phone, String message) {
        // SMS provider integration point (e.g. Twilio, AWS SNS)
        Notification notification = Notification.builder()
                .userId(userId)
                .orderId(orderId)
                .type(Notification.NotificationType.SMS)
                .message(message)
                .status(Notification.NotificationStatus.SENT)  // mock success
                .sentAt(LocalDateTime.now())
                .build();
        notificationRepository.save(notification);
        log.info("SMS (mock) to {} for orderId={}: {}", phone, orderId, message);
    }

    public void sendPush(Long userId, Long orderId, String title, String body) {
        // Push notification provider integration point (e.g. Firebase FCM)
        Notification notification = Notification.builder()
                .userId(userId)
                .orderId(orderId)
                .type(Notification.NotificationType.PUSH)
                .subject(title)
                .message(body)
                .status(Notification.NotificationStatus.SENT)  // mock success
                .sentAt(LocalDateTime.now())
                .build();
        notificationRepository.save(notification);
        log.info("Push (mock) to userId={} for orderId={}: {}", userId, orderId, title);
    }
}
