package com.crossborder.copilot;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.crossborder.copilot.mapper")
public class CopilotCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(CopilotCoreApplication.class, args);
    }
}
