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

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 订单仓储。直接使用 Spring Data JPA 派生查询，命名规则约定即为 SQL：
 * {@code findByPassengerNameOrderByCreatedAtDesc} 等价于按乘客姓名查询并按创建时间倒序。
 */
public interface FlightOrderRepository extends JpaRepository<FlightOrderEntity, String> {

    List<FlightOrderEntity> findByPassengerNameOrderByCreatedAtDesc(String passengerName);
}
