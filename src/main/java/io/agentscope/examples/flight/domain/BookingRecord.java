/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.domain;

/**
 * 出票成功后的订单视图 POJO。仅用于工具层在内存中传递，正式的持久化模型见
 * {@code repo.FlightOrderEntity}。
 */
public class BookingRecord {

    public String orderId;
    public String flightNo;
    public String passengerName;
    public String idNumber;
    public String cabin;
    public Double totalPrice;
    public String status;

    public BookingRecord() {}

    public BookingRecord(
            String orderId,
            String flightNo,
            String passengerName,
            String idNumber,
            String cabin,
            Double totalPrice,
            String status) {
        this.orderId = orderId;
        this.flightNo = flightNo;
        this.passengerName = passengerName;
        this.idNumber = idNumber;
        this.cabin = cabin;
        this.totalPrice = totalPrice;
        this.status = status;
    }
}
