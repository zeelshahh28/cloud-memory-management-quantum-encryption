package com.zeelshah.cloudmemory.controller;

import com.zeelshah.cloudmemory.dto.AllocationResponse;
import com.zeelshah.cloudmemory.dto.MonitoringSummary;
import com.zeelshah.cloudmemory.dto.SecurityLogResponse;
import com.zeelshah.cloudmemory.dto.StrategyDemoResult;
import com.zeelshah.cloudmemory.security.AuthInterceptor;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.service.CloudMemoryService;
import com.zeelshah.cloudmemory.service.FragmentationDemoService;
import com.zeelshah.cloudmemory.service.MonitoringService;
import com.zeelshah.cloudmemory.service.SecurityLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/monitoring")
public class MonitoringController {

    private final MonitoringService monitoringService;
    private final CloudMemoryService cloudMemoryService;
    private final SecurityLogService securityLogService;
    private final FragmentationDemoService demoService;

    public MonitoringController(MonitoringService monitoringService, CloudMemoryService cloudMemoryService,
                                SecurityLogService securityLogService, FragmentationDemoService demoService) {
        this.monitoringService = monitoringService;
        this.cloudMemoryService = cloudMemoryService;
        this.securityLogService = securityLogService;
        this.demoService = demoService;
    }

    @GetMapping("/summary")
    public MonitoringSummary summary() {
        return monitoringService.summary();
    }

    /** Allocation history: every block ever allocated, including freed ones. */
    @GetMapping("/allocation-history")
    public List<AllocationResponse> allocationHistory(
            @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user) {
        return cloudMemoryService.list(user).stream().map(AllocationResponse::from).toList();
    }

    @GetMapping("/security-log")
    public List<SecurityLogResponse> securityLog(
            @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user) {
        return securityLogService.recentEntries(user);
    }

    @GetMapping("/fragmentation-demo")
    public List<StrategyDemoResult> fragmentationDemo() {
        return demoService.compareStrategies();
    }
}
