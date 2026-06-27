package com.fooddelivery.common.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class NotificationEvent extends BaseEvent {

    public enum NotificationType { EMAIL, SMS, PUSH, ALL }

    private Long userId;
    private Long orderId;
    private NotificationType notificationType;
    private String subject;
    private String message;
    private String email;
    private String phone;
}
