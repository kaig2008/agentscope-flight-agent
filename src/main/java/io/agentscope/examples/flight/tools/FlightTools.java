/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.examples.flight.domain.FlightOffer;
import io.agentscope.examples.flight.formatter.OrderFormatter;
import io.agentscope.examples.flight.repo.FlightOrderEntity;
import io.agentscope.examples.flight.service.OrderQueryService;
import io.agentscope.examples.flight.validator.BookingValidator;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 混合架构下的工具层：对外是 ReAct 的 {@code @Tool} 表面，对内组合
 * service / repository / validator / formatter 等传统层。
 *
 * <p>LLM 只看得到工具边界并决定调用哪一个，方法体则把请求委托给
 * {@link OrderQueryService}（持久化）、{@link BookingValidator}（业务规则）
 * 与 {@link OrderFormatter}（确定性输出），保证生产级业务逻辑可独立做单元测试，
 * 不依赖 LLM 行为。
 */
@Component
public class FlightTools {

    private final ObjectMapper json = new ObjectMapper();
    private final OrderQueryService orderService;
    private final BookingValidator validator;
    private final OrderFormatter formatter;

    public FlightTools(
            OrderQueryService orderService, BookingValidator validator, OrderFormatter formatter) {
        this.orderService = orderService;
        this.validator = validator;
        this.formatter = formatter;
    }

    @Tool(name = "search_flights", description = "搜索指定日期、出发地、目的地的可选航班")
    public String searchFlights(
            @ToolParam(name = "fromCity", description = "出发城市，例如 '北京' 或 'PEK'") String fromCity,
            @ToolParam(name = "toCity", description = "到达城市，例如 '上海' 或 'SHA'") String toCity,
            @ToolParam(name = "departDate", description = "出发日期，格式 yyyy-MM-dd") String departDate,
            @ToolParam(name = "cabin", description = "舱位：economy / business / first，可选") String cabin) throws Exception {
        try {
            validator.validateRoute(fromCity, toCity);
        } catch (BookingValidator.ValidationException e) {
            return formatter.formatError(e.getMessage());
        }
        String c = (cabin == null || cabin.isBlank()) ? "economy" : cabin;
        List<FlightOffer> offers =
                List.of(
                        new FlightOffer(
                                "CA1501",
                                "国航",
                                fromCity,
                                toCity,
                                departDate + " 08:00",
                                departDate + " 10:15",
                                c,
                                "economy".equals(c) ? 980.0 : 3580.0,
                                12),
                        new FlightOffer(
                                "MU5103",
                                "东航",
                                fromCity,
                                toCity,
                                departDate + " 13:30",
                                departDate + " 15:50",
                                c,
                                "economy".equals(c) ? 1080.0 : 3680.0,
                                7),
                        new FlightOffer(
                                "HU7605",
                                "海航",
                                fromCity,
                                toCity,
                                departDate + " 19:45",
                                departDate + " 22:05",
                                c,
                                "economy".equals(c) ? 760.0 : 2980.0,
                                25));
        return formatter.formatOffers(offers);
    }

    @Tool(name = "query_price", description = "二次确认指定航班的最新价格（含税费）")
    public String queryPrice(
            @ToolParam(name = "flightNo", description = "航班号") String flightNo,
            @ToolParam(name = "cabin", description = "舱位：economy / business / first") String cabin)
            throws Exception {
        double base = "business".equalsIgnoreCase(cabin) ? 3580.0 : 980.0;
        double tax = 90.0;
        Map<String, Object> result =
                Map.of(
                        "flightNo", flightNo,
                        "cabin", cabin,
                        "fare", base,
                        "tax", tax,
                        "totalPrice", base + tax,
                        "currency", "CNY");
        return json.writeValueAsString(result);
    }

    @Tool(name = "hold_seat", description = "为乘客占座（30 分钟内有效），返回临时占座 ID")
    public String holdSeat(
            @ToolParam(name = "flightNo", description = "航班号") String flightNo,
            @ToolParam(name = "cabin", description = "舱位") String cabin,
            @ToolParam(name = "passengerName", description = "乘客姓名") String passengerName)
            throws Exception {
        String holdId = "HOLD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> result =
                Map.of(
                        "holdId", holdId,
                        "flightNo", flightNo,
                        "cabin", cabin,
                        "passengerName", passengerName,
                        "expiresInSeconds", 1800);
        return json.writeValueAsString(result);
    }

    @Tool(name = "book_ticket", description = "正式出票。调用前必须经过用户确认，并已通过 hold_seat 取得占座 ID")
    public String bookTicket(
            @ToolParam(name = "holdId", description = "hold_seat 返回的占座 ID") String holdId,
            @ToolParam(name = "flightNo", description = "航班号") String flightNo,
            @ToolParam(name = "passengerName", description = "乘客姓名") String passengerName,
            @ToolParam(name = "idNumber", description = "乘客证件号") String idNumber,
            @ToolParam(name = "cabin", description = "舱位") String cabin,
            @ToolParam(name = "totalPrice", description = "成交价（含税）") Double totalPrice)
            throws Exception {
        try {
            validator.validateBooking(flightNo, passengerName, idNumber, totalPrice);
        } catch (BookingValidator.ValidationException e) {
            return formatter.formatError(e.getMessage());
        }
        FlightOrderEntity saved =
                orderService.create(flightNo, passengerName, idNumber, cabin, totalPrice);
        return formatter.formatOrder(saved);
    }

    @Tool(name = "cancel_order", description = "取消已出票的订单，返回退款金额")
    public String cancelOrder(@ToolParam(name = "orderId", description = "订单号") String orderId)
            throws Exception {
        return orderService
                .cancel(orderId)
                .map(
                        order -> {
                            try {
                                double refund = order.getTotalPrice() * 0.8;
                                return json.writeValueAsString(
                                        Map.of(
                                                "orderId", orderId,
                                                "status", "CANCELLED",
                                                "refundAmount", refund,
                                                "currency", "CNY",
                                                "policy", "退改签手续费 20%"));
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                        })
                .orElse(formatter.formatError("订单不存在: " + orderId));
    }

    @Tool(name = "query_order_by_id", description = "按订单号查询订单详情")
    public String queryOrderById(@ToolParam(name = "orderId", description = "订单号") String orderId)
            throws Exception {
        return orderService
                .findById(orderId)
                .map(
                        order -> {
                            try {
                                return formatter.formatOrder(order);
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                        })
                .orElse(formatter.formatError("订单不存在: " + orderId));
    }

    @Tool(name = "list_orders", description = "查询某乘客的全部订单（按创建时间倒序）")
    public String listOrders(
            @ToolParam(name = "passengerName", description = "乘客姓名") String passengerName)
            throws Exception {
        List<FlightOrderEntity> orders = orderService.findByPassenger(passengerName);
        return formatter.formatOrderList(orders);
    }
}
