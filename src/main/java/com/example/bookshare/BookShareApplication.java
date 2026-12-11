package com.example.bookshare;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@MapperScan("com.example.bookshare.mapper")
@SpringBootApplication
public class BookShareApplication {

    public static void main(String[] args) {
        SpringApplication.run(BookShareApplication.class, args);
    }
}
