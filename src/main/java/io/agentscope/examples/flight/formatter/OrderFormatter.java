/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.formatter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.examples.flight.domain.FlightOffer;
import io.agentscope.examples.flight.repo.FlightOrderEntity;
import io.agentscope.examples.flight.util.StrKit;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把工具返回值格式化成 LLM 易于复述的结构。保持序列化的确定性，
 * 防止 LLM 在重组 JSON 时编造或重排字段。
 */
@Component
public class OrderFormatter {

    private final ObjectMapper json = new ObjectMapper();

    public String formatOffers(List<FlightOffer> offers) throws Exception {
        return json.writeValueAsString(offers);
    }

    public String formatOrder(FlightOrderEntity order) throws Exception {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("orderId", order.getOrderId());
        view.put("flightNo", order.getFlightNo());
        view.put("passengerName", order.getPassengerName());
        view.put("cabin", order.getCabin());
        view.put("totalPrice", order.getTotalPrice());
        view.put("currency", "CNY");
        view.put("status", order.getStatus());
        view.put("createdAt", StrKit.get(order.getCreatedAt()));
        return json.writeValueAsString(view);
    }

    public String formatOrderList(List<FlightOrderEntity> orders) throws Exception {
        return json.writeValueAsString(orders.stream().map(this::toMap).toList());
    }

    private Map<String, Object> toMap(FlightOrderEntity o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderId", o.getOrderId());
        m.put("flightNo", o.getFlightNo());
        m.put("passengerName", o.getPassengerName());
        m.put("cabin", o.getCabin());
        m.put("totalPrice", o.getTotalPrice());
        m.put("status", o.getStatus());
        return m;
    }

    public String formatError(String message) throws Exception {
        return json.writeValueAsString(Map.of("error", message));
    }
}
