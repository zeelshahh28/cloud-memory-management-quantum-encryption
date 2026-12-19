package com.zeelshah.cloudmemory.controller;

import com.zeelshah.cloudmemory.dto.AllocationRequest;
import com.zeelshah.cloudmemory.dto.AllocationResponse;
import com.zeelshah.cloudmemory.dto.DataResponse;
import com.zeelshah.cloudmemory.dto.IntegrityResponse;
import com.zeelshah.cloudmemory.dto.MessageResponse;
import com.zeelshah.cloudmemory.dto.PermissionRequest;
import com.zeelshah.cloudmemory.dto.StoreDataRequest;
import com.zeelshah.cloudmemory.security.AuthInterceptor;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.service.CloudMemoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Controllers only translate HTTP to service calls; the rules live in the service layer. */
@RestController
@RequestMapping("/api/allocations")
public class AllocationController {

    private final CloudMemoryService service;

    public AllocationController(CloudMemoryService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AllocationResponse allocate(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                       @Valid @RequestBody AllocationRequest request) {
        return AllocationResponse.from(
                service.allocate(user, request.sizeKb(), request.strategy(), request.label()));
    }

    @GetMapping
    public List<AllocationResponse> list(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user) {
        return service.list(user).stream().map(AllocationResponse::from).toList();
    }

    @GetMapping("/{id}")
    public AllocationResponse get(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                  @PathVariable Long id) {
        return AllocationResponse.from(service.get(user, id));
    }

    @DeleteMapping("/{id}")
    public MessageResponse free(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                @PathVariable Long id) {
        service.free(user, id);
        return new MessageResponse("Allocation " + id + " freed");
    }

    @PutMapping("/{id}/data")
    public MessageResponse storeData(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                     @PathVariable Long id,
                                     @Valid @RequestBody StoreDataRequest request) {
        service.storeData(user, id, request.data());
        return new MessageResponse("Data encrypted, signed and stored");
    }

    @GetMapping("/{id}/data")
    public DataResponse readData(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                 @PathVariable Long id) {
        return new DataResponse(id, service.readData(user, id));
    }

    @GetMapping("/{id}/verify")
    public IntegrityResponse verify(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                    @PathVariable Long id) {
        return new IntegrityResponse(id, service.verifyIntegrity(user, id));
    }

    @PostMapping("/{id}/permissions")
    public MessageResponse grant(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                 @PathVariable Long id,
                                 @Valid @RequestBody PermissionRequest request) {
        service.grantAccess(user, id, request.username(), request.canRead(), request.canWrite());
        return new MessageResponse("Access updated for " + request.username());
    }

    @DeleteMapping("/{id}/permissions/{username}")
    public MessageResponse revoke(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                  @PathVariable Long id,
                                  @PathVariable String username) {
        service.revokeAccess(user, id, username);
        return new MessageResponse("Access revoked for " + username);
    }
}
