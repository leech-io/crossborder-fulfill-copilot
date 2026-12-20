package com.crossborder.copilot;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan(basePackages = "com.crossborder.copilot", annotationClass = Mapper.class)
public class CopilotCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(CopilotCoreApplication.class, args);
    }
}
