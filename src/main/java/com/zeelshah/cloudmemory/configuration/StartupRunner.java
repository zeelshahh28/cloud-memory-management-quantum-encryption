package com.zeelshah.cloudmemory.configuration;

import com.zeelshah.cloudmemory.service.CloudMemoryService;
import com.zeelshah.cloudmemory.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Work that has to happen once, right after the application starts. */
@Component
public class StartupRunner implements ApplicationRunner {

    private final CloudMemoryService cloudMemoryService;
    private final UserService userService;
    private final String adminUsername;
    private final String adminPassword;

    public StartupRunner(CloudMemoryService cloudMemoryService,
                         UserService userService,
                         @Value("${cloudmemory.admin.username}") String adminUsername,
                         @Value("${cloudmemory.admin.password}") String adminPassword) {
        this.cloudMemoryService = cloudMemoryService;
        this.userService = userService;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        cloudMemoryService.restoreSimulationFromDatabase();
        if (!adminPassword.isBlank()) {
            userService.createAdminIfMissing(adminUsername, adminPassword);
        }
    }
}
