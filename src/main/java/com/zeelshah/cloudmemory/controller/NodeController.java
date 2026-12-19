package com.zeelshah.cloudmemory.controller;

import com.zeelshah.cloudmemory.cloud.NodeStatus;
import com.zeelshah.cloudmemory.dto.MessageResponse;
import com.zeelshah.cloudmemory.dto.NodeAvailabilityRequest;
import com.zeelshah.cloudmemory.security.AuthInterceptor;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.service.CloudMemoryService;
import com.zeelshah.cloudmemory.service.MonitoringService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/nodes")
public class NodeController {

    private final MonitoringService monitoringService;
    private final CloudMemoryService cloudMemoryService;

    public NodeController(MonitoringService monitoringService, CloudMemoryService cloudMemoryService) {
        this.monitoringService = monitoringService;
        this.cloudMemoryService = cloudMemoryService;
    }

    @GetMapping
    public List<NodeStatus> listNodes() {
        return monitoringService.nodes();
    }

    /** Simulates a node going offline or coming back. Administrators only. */
    @PatchMapping("/{name}/availability")
    public MessageResponse setAvailability(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                           @PathVariable String name,
                                           @Valid @RequestBody NodeAvailabilityRequest request) {
        cloudMemoryService.setNodeAvailability(user, name, request.available());
        return new MessageResponse("Node " + name + (request.available() ? " is online" : " is offline"));
    }
}
