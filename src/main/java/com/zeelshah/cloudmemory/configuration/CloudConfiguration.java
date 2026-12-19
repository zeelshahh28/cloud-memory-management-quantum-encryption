package com.zeelshah.cloudmemory.configuration;

import com.zeelshah.cloudmemory.cloud.CloudMemoryPool;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class CloudConfiguration {

    /** Builds the simulated cloud from entries such as "node-1:1024" (name and size in KB). */
    @Bean
    public CloudMemoryPool cloudMemoryPool(@Value("${cloudmemory.cloud.nodes}") List<String> nodeDefinitions) {
        CloudMemoryPool pool = new CloudMemoryPool();
        for (String definition : nodeDefinitions) {
            String[] parts = definition.trim().split(":");
            if (parts.length != 2) {
                throw new InvalidRequestException("Node definition must look like name:sizeKb, got " + definition);
            }
            pool.addNode(parts[0], Integer.parseInt(parts[1]));
        }
        return pool;
    }
}
