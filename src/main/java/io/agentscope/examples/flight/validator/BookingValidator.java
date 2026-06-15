/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.validator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 出票前的业务规则校验器。强制执行<strong>不能</strong>交给 LLM 决定的规则：
 * 价格上限、航线黑名单、证件号格式。校验失败抛出 {@link ValidationException}，
 * 由工具层捕获后回写给 Agent，让 LLM 致歉或引导重试。
 */
@Component
public class BookingValidator {

    private static final Set<String> BLACKLIST_ROUTES = Set.of();

    private final double maxPrice;

    public BookingValidator(@Value("${flight-agent.validator.max-price:50000}") double maxPrice) {
        this.maxPrice = maxPrice;
    }

    public void validateBooking(String flightNo, String passengerName, String idNumber, Double totalPrice) {
        if (flightNo == null || flightNo.isBlank()) {
            throw new ValidationException("flightNo 不能为空");
        }
        if (passengerName == null || passengerName.isBlank()) {
            throw new ValidationException("乘客姓名不能为空");
        }
        if (idNumber == null || idNumber.length() < 6) {
            throw new ValidationException("证件号格式不正确");
        }
        if (totalPrice == null || totalPrice <= 0) {
            throw new ValidationException("票价无效");
        }
        if (totalPrice > maxPrice) {
            throw new ValidationException("票价超过单笔上限 " + maxPrice + " 元，需要走特殊审批，请联系人工客服");
        }
    }

    public void validateRoute(String fromCity, String toCity) {
        String key = fromCity + "->" + toCity;
        if (BLACKLIST_ROUTES.contains(key)) {
            throw new ValidationException("航线 " + key + " 暂不支持在线预订");
        }
    }

    public static class ValidationException extends RuntimeException {
        public ValidationException(String msg) {
            super(msg);
        }
    }
}
