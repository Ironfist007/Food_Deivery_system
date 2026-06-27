package com.fooddelivery.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Base class for all Kafka events.
 * eventId is the idempotency key — consumers must check this before processing.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public abstract class BaseEvent {

    /** Unique event ID — used by consumers to detect and ignore duplicates. */
    private UUID eventId;

    /** Type discriminator, e.g. "ORDER_CREATED", "PAYMENT_COMPLETED". */
    private String eventType;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    /** The service that produced this event. */
    private String source;

    public static UUID newEventId() {
        return UUID.randomUUID();
    }
}
