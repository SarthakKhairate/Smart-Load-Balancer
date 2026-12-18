package com.lb;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication @EnableScheduling @ConfigurationPropertiesScan
public class LbApplication { public static void main(String[] a){ SpringApplication.run(LbApplication.class, a); } }
