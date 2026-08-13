package com.example.app.order.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;


@Component
@RequiredArgsConstructor
public class OrderCodeGenerator {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EntityManager entityManager;

    public String generate() {
        Number next = (Number) entityManager
                .createNativeQuery("SELECT nextval('order_code_seq')")
                .getSingleResult();
        return "OFL-%s-%06d".formatted(LocalDate.now().format(DATE_FMT), next.longValue());
    }
}
