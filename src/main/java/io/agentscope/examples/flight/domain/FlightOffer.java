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

import lombok.Data;

/**
 * 航班搜索返回的可选航班 POJO。{@code search_flights} 工具会以列表形式返回多条供 LLM 推荐。
 */
@Data
public class FlightOffer {

    private String flightNo;
    private String airline;
    private String fromCity;
    private String toCity;
    private String departTime;
    private String arriveTime;
    private String cabin;
    private Double price;
    private Integer seatsAvailable;

    public FlightOffer() {
    }

    public FlightOffer(
            String flightNo,
            String airline,
            String fromCity,
            String toCity,
            String departTime,
            String arriveTime,
            String cabin,
            Double price,
            Integer seatsAvailable) {
        this.flightNo = flightNo;
        this.airline = airline;
        this.fromCity = fromCity;
        this.toCity = toCity;
        this.departTime = departTime;
        this.arriveTime = arriveTime;
        this.cabin = cabin;
        this.price = price;
        this.seatsAvailable = seatsAvailable;
    }
}
