package com.simon.agentcraft;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan({"com.simon.agentcraft.mapper", "com.simon.agentcraft.techblog.mapper", "com.simon.agentcraft.abtest.mapper", "com.simon.agentcraft.training", "com.simon.agentcraft.openapi", "com.simon.agentcraft.compliance.mapper", "com.simon.agentcraft.security.rbac.mapper", "com.simon.agentcraft.billing.mapper"})
@EnableAsync
@EnableScheduling
public class AgentCraftApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentCraftApplication.class, args);
    }
}
