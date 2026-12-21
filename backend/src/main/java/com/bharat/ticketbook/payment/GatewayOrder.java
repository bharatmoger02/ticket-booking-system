package com.bharat.ticketbook.payment;

import java.math.BigDecimal;

public record GatewayOrder(String orderId, BigDecimal amount, String currency) {}