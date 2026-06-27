package com.fooddelivery.common.events;

/**
 * Central registry of all Kafka topic names.
 * Use dot-notation consistently across the entire system.
 */
public final class KafkaTopics {

    private KafkaTopics() {}

    // Order lifecycle
    public static final String ORDERS_CREATED   = "orders.created";
    public static final String ORDERS_CANCELLED = "orders.cancelled";

    // Inventory
    public static final String INVENTORY_CHECKED = "inventory.checked";
    public static final String INVENTORY_FAILED  = "inventory.failed";

    // Payment
    public static final String PAYMENT_COMPLETED = "payment.completed";
    public static final String PAYMENT_FAILED    = "payment.failed";

    // Delivery
    public static final String DELIVERY_ASSIGNED  = "delivery.assigned";
    public static final String DELIVERY_STARTED   = "delivery.started";
    public static final String DELIVERY_COMPLETED = "delivery.completed";

    // Cross-cutting
    public static final String NOTIFICATIONS = "notifications";
    public static final String AUDIT_LOGS    = "audit.logs";

    // Dead Letter Queues
    public static final String ORDERS_DLQ  = "orders.dlq";
    public static final String PAYMENT_DLQ = "payment.dlq";
}
