package com.example.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;


@SpringBootApplication
public class OrderApiApplication {

    public static void main(String[] args) {
        System.setProperty("net.bytebuddy.experimental", "true");
        SpringApplication.run(OrderApiApplication.class, args);
    }
}
