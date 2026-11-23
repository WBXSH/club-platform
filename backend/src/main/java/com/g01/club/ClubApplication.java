package com.g01.club;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * G01 社团活动与经费申请平台 · 启动类
 */
@SpringBootApplication
@EnableTransactionManagement
@MapperScan("com.g01.club.mapper")
public class ClubApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClubApplication.class, args);
    }
}
