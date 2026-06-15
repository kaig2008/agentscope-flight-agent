/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package io.agentscope.examples.flight.service;

import io.agentscope.examples.flight.repo.FlightOrderEntity;
import io.agentscope.examples.flight.repo.FlightOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 订单领域服务。封装事务边界，对外提供"创建 / 查询 / 取消"语义化操作，
 * 屏蔽工具层对 Repository 的直接依赖。
 *
 * <p>订单号生成策略：{@code ORD-} + UUID 前 10 位（大写）。生产环境建议替换为
 * 雪花 ID 或带分库前缀的全局 ID。
 */
@Service
public class OrderQueryService {

    private final FlightOrderRepository repo;

    public OrderQueryService(FlightOrderRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public FlightOrderEntity create(String flightNo,
                                    String passengerName,
                                    String idNumber,
                                    String cabin,
                                    Double totalPrice) {
        String orderId = "ORD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        FlightOrderEntity entity = new FlightOrderEntity(orderId,
                flightNo,
                passengerName,
                idNumber,
                cabin,
                totalPrice,
                "CONFIRMED",
                Instant.now());
        return repo.save(entity);
    }

    @Transactional(readOnly = true)
    public Optional<FlightOrderEntity> findById(String orderId) {
        return repo.findById(orderId);
    }

    @Transactional(readOnly = true)
    public List<FlightOrderEntity> findByPassenger(String passengerName) {
        return repo.findByPassengerNameOrderByCreatedAtDesc(passengerName);
    }

    @Transactional
    public Optional<FlightOrderEntity> cancel(String orderId) {
        return repo.findById(orderId)
                .map(
                        entity -> {
                            entity.setStatus("CANCELLED");
                            return repo.save(entity);
                        });
    }
}
