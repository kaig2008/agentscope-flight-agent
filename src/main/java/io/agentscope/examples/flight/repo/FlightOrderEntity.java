/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.repo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 机票订单的 JPA 实体。对应 H2 中的 {@code flight_order} 表，由 Hibernate 在首次启动时
 * 通过 {@code ddl-auto=update} 自动建表。
 */
@Entity
@Table(name = "flight_order")
public class FlightOrderEntity {

    @Id
    private String orderId;

    @Column
    private String flightNo;

    @Column
    private String passengerName;

    @Column
    private String idNumber;

    @Column
    private String cabin;

    @Column
    private Double totalPrice;

    @Column
    private String status;

    @Column
    private Instant createdAt;

    public FlightOrderEntity() {
    }

    public FlightOrderEntity(String orderId,
                             String flightNo,
                             String passengerName,
                             String idNumber,
                             String cabin,
                             Double totalPrice,
                             String status,
                             Instant createdAt) {
        this.orderId = orderId;
        this.flightNo = flightNo;
        this.passengerName = passengerName;
        this.idNumber = idNumber;
        this.cabin = cabin;
        this.totalPrice = totalPrice;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getFlightNo() {
        return flightNo;
    }

    public void setFlightNo(String flightNo) {
        this.flightNo = flightNo;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public String getIdNumber() {
        return idNumber;
    }

    public void setIdNumber(String idNumber) {
        this.idNumber = idNumber;
    }

    public String getCabin() {
        return cabin;
    }

    public void setCabin(String cabin) {
        this.cabin = cabin;
    }

    public Double getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(Double totalPrice) {
        this.totalPrice = totalPrice;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
