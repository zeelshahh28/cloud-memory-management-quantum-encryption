package com.zeelshah.cloudmemory;

import com.jayway.jsonpath.JsonPath;
import com.zeelshah.cloudmemory.cloud.CloudMemoryPool;
import com.zeelshah.cloudmemory.memory.MemoryBlock;
import com.zeelshah.cloudmemory.model.MemoryAllocation;
import com.zeelshah.cloudmemory.model.StoredData;
import com.zeelshah.cloudmemory.repository.AccessGrantRepository;
import com.zeelshah.cloudmemory.repository.MemoryAllocationRepository;
import com.zeelshah.cloudmemory.repository.UserAccountRepository;
import com.zeelshah.cloudmemory.security.KeyVault;
import com.zeelshah.cloudmemory.security.PostQuantumCrypto;
import com.zeelshah.cloudmemory.service.AccessControlService;
import com.zeelshah.cloudmemory.service.CloudMemoryService;
import com.zeelshah.cloudmemory.service.SecurityLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises the whole application through its REST API: controllers, services, JPA on H2,
 * and the real post-quantum cryptography.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    private static final String USER_PASSWORD = "a-long-test-password";
    private static final AtomicInteger counter = new AtomicInteger();

    @DynamicPropertySource
    static void randomSecrets(DynamicPropertyRegistry registry) {
        byte[] masterKey = new byte[32];
        new SecureRandom().nextBytes(masterKey);
        registry.add("cloudmemory.security.master-key", () -> Base64.getEncoder().encodeToString(masterKey));
        registry.add("cloudmemory.admin.password", () -> ADMIN_PASSWORD);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MemoryAllocationRepository allocationRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private AccessGrantRepository grantRepository;

    @Autowired
    private PostQuantumCrypto crypto;

    @Autowired
    private KeyVault keyVault;

    @Autowired
    private AccessControlService accessControl;

    @Autowired
    private SecurityLogService securityLog;

    private record Account(String username, String token) {
    }

    // ---------- authentication ----------

    @Test
    void registrationRejectsDuplicateNamesAndWeakInput() throws Exception {
        Account alice = newUser("alice");

        call(HttpMethod.POST, "/api/auth/register", null, credentials(alice.username(), USER_PASSWORD))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/auth/register", null, credentials("x", USER_PASSWORD))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/auth/register", null, credentials(unique("bob"), "short"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndMissingTokenAreRejected() throws Exception {
        Account alice = newUser("alice");

        call(HttpMethod.POST, "/api/auth/login", null, credentials(alice.username(), "wrong-password-123"))
                .andExpect(status().isUnauthorized());
        call(HttpMethod.POST, "/api/auth/login", null, credentials("nobody_here", USER_PASSWORD))
                .andExpect(status().isUnauthorized());
        call(HttpMethod.GET, "/api/allocations", null, null).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, "/api/allocations", "not-a-real-token", null).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutInvalidatesTheToken() throws Exception {
        Account alice = newUser("alice");

        call(HttpMethod.POST, "/api/auth/logout", alice.token(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/allocations", alice.token(), null).andExpect(status().isUnauthorized());
    }

    // ---------- allocation, encryption and integrity ----------

    @Test
    void dataIsStoredEncryptedAndReadBackThroughTheApi() throws Exception {
        Account alice = newUser("alice");
        long id = allocate(alice, 64);
        String secret = "TOP-SECRET-REPORT: launch codes";

        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"" + secret + "\"}")
                .andExpect(status().isOk());

        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(secret));
        call(HttpMethod.GET, "/api/allocations/" + id + "/verify", alice.token(), null)
                .andExpect(jsonPath("$.signatureValid").value(true));

        // What the database holds is ciphertext, never the plain text
        StoredData stored = allocationRepository.findById(id).orElseThrow().getStoredData();
        String rawCiphertext = new String(stored.ciphertext(), StandardCharsets.ISO_8859_1);
        assertFalse(rawCiphertext.contains("TOP-SECRET"));
    }

    @Test
    void tamperedStorageIsDetectedAndNeverDecrypted() throws Exception {
        Account alice = newUser("alice");
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"original\"}")
                .andExpect(status().isOk());

        MemoryAllocation allocation = allocationRepository.findById(id).orElseThrow();
        StoredData stored = allocation.getStoredData();
        byte[] damaged = stored.ciphertext().clone();
        damaged[0] ^= 1;
        allocation.setStoredData(new StoredData(stored.kemCiphertext(), stored.iv(), damaged,
                stored.signature(), stored.storedAt()));
        allocationRepository.save(allocation);

        call(HttpMethod.GET, "/api/allocations/" + id + "/verify", alice.token(), null)
                .andExpect(jsonPath("$.signatureValid").value(false));
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(status().isConflict());
    }

    @Test
    void freeingABlockErasesItsDataAndKeys() throws Exception {
        Account alice = newUser("alice");
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"temporary\"}")
                .andExpect(status().isOk());

        call(HttpMethod.DELETE, "/api/allocations/" + id, alice.token(), null).andExpect(status().isOk());

        MemoryAllocation freed = allocationRepository.findById(id).orElseThrow();
        assertNull(freed.getStoredData());
        assertNull(freed.getKeys());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(status().isNotFound());
        call(HttpMethod.DELETE, "/api/allocations/" + id, alice.token(), null).andExpect(status().isNotFound());
    }

    // ---------- access control ----------

    @Test
    void otherUsersCannotTouchAProtectedBlockAndTheAttemptIsLogged() throws Exception {
        Account alice = newUser("alice");
        Account bob = newUser("bob");
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"private\"}")
                .andExpect(status().isOk());

        call(HttpMethod.GET, "/api/allocations/" + id + "/data", bob.token(), null).andExpect(status().isForbidden());
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", bob.token(), "{\"data\":\"overwrite\"}")
                .andExpect(status().isForbidden());
        call(HttpMethod.DELETE, "/api/allocations/" + id, bob.token(), null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/allocations/" + id, bob.token(), null).andExpect(status().isForbidden());

        call(HttpMethod.GET, "/api/monitoring/security-log", bob.token(), null)
                .andExpect(jsonPath("$[?(@.operation=='ACCESS_DENIED')]").isNotEmpty());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(jsonPath("$.data").value("private"));
    }

    @Test
    void ownerCanShareReadOnlyAndRevokeAgain() throws Exception {
        Account alice = newUser("alice");
        Account bob = newUser("bob");
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"shared note\"}")
                .andExpect(status().isOk());

        call(HttpMethod.POST, "/api/allocations/" + id + "/permissions", alice.token(),
                "{\"username\":\"" + bob.username() + "\",\"canRead\":true,\"canWrite\":false}")
                .andExpect(status().isOk());

        call(HttpMethod.GET, "/api/allocations/" + id + "/data", bob.token(), null)
                .andExpect(jsonPath("$.data").value("shared note"));
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", bob.token(), "{\"data\":\"x\"}")
                .andExpect(status().isForbidden());
        call(HttpMethod.POST, "/api/allocations/" + id + "/permissions", bob.token(),
                "{\"username\":\"" + bob.username() + "\",\"canRead\":true,\"canWrite\":true}")
                .andExpect(status().isForbidden());

        call(HttpMethod.DELETE, "/api/allocations/" + id + "/permissions/" + bob.username(), alice.token(), null)
                .andExpect(status().isOk());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", bob.token(), null).andExpect(status().isForbidden());
    }

    @Test
    void administratorCanFreeABlockButCannotReadItsData() throws Exception {
        Account alice = newUser("alice");
        Account admin = adminAccount();
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"private\"}")
                .andExpect(status().isOk());

        call(HttpMethod.GET, "/api/allocations/" + id, admin.token(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", admin.token(), null).andExpect(status().isForbidden());
        call(HttpMethod.DELETE, "/api/allocations/" + id, admin.token(), null).andExpect(status().isOk());
    }

    // ---------- cloud nodes and monitoring ----------

    @Test
    void offlineNodeBlocksDataAccessUntilItComesBack() throws Exception {
        Account alice = newUser("alice");
        Account admin = adminAccount();
        long id = allocate(alice, 16);
        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"on a node\"}")
                .andExpect(status().isOk());
        String node = allocationRepository.findById(id).orElseThrow().getNodeName();

        call(HttpMethod.PATCH, "/api/nodes/" + node + "/availability", alice.token(), "{\"available\":false}")
                .andExpect(status().isForbidden());
        call(HttpMethod.PATCH, "/api/nodes/" + node + "/availability", admin.token(), "{\"available\":false}")
                .andExpect(status().isOk());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(status().isServiceUnavailable());

        call(HttpMethod.PATCH, "/api/nodes/" + node + "/availability", admin.token(), "{\"available\":true}")
                .andExpect(status().isOk());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(jsonPath("$.data").value("on a node"));
    }

    @Test
    void monitoringReportsUtilizationAndNodeStatus() throws Exception {
        Account alice = newUser("alice");
        allocate(alice, 100);

        call(HttpMethod.GET, "/api/monitoring/summary", alice.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overall.totalKb").value(4096))
                .andExpect(jsonPath("$.overall.usedKb").isNumber())
                .andExpect(jsonPath("$.nodes.length()").value(3))
                .andExpect(jsonPath("$.activeAllocations").isNumber());
        call(HttpMethod.GET, "/api/monitoring/allocation-history", alice.token(), null)
                .andExpect(jsonPath("$[0].owner").value(alice.username()));
        call(HttpMethod.GET, "/api/monitoring/security-log", alice.token(), null)
                .andExpect(jsonPath("$[?(@.operation=='ALLOCATE')]").isNotEmpty());
    }

    @Test
    void fragmentationDemoShowsHowTheStrategiesDiffer() throws Exception {
        Account alice = newUser("alice");

        call(HttpMethod.GET, "/api/monitoring/fragmentation-demo", alice.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].strategy").value("FIRST_FIT"))
                .andExpect(jsonPath("$[0].smallRequestPlacedAt").value(10))
                .andExpect(jsonPath("$[0].largeRequestFits").value(false))
                .andExpect(jsonPath("$[1].strategy").value("BEST_FIT"))
                .andExpect(jsonPath("$[1].smallRequestPlacedAt").value(50))
                .andExpect(jsonPath("$[1].largeRequestFits").value(true));
    }

    // ---------- invalid requests ----------

    @Test
    void invalidRequestsGetClearErrorResponses() throws Exception {
        Account alice = newUser("alice");

        call(HttpMethod.POST, "/api/allocations", alice.token(), "{\"sizeKb\":0}").andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/allocations", alice.token(), "{\"sizeKb\":-4}").andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/allocations", alice.token(), "{}").andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/allocations", alice.token(), "{not json").andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/allocations", alice.token(), "{\"sizeKb\":8,\"strategy\":\"WORST_FIT\"}")
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/allocations", alice.token(), "{\"sizeKb\":999999}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString());
        call(HttpMethod.GET, "/api/allocations/999999", alice.token(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, "/api/allocations/abc", alice.token(), null).andExpect(status().isBadRequest());
    }

    @Test
    void dataLargerThanTheBlockIsRefused() throws Exception {
        Account alice = newUser("alice");
        long id = allocate(alice, 1);
        String tooLarge = "x".repeat(1025);

        call(HttpMethod.PUT, "/api/allocations/" + id + "/data", alice.token(), "{\"data\":\"" + tooLarge + "\"}")
                .andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/allocations/" + id + "/data", alice.token(), null)
                .andExpect(status().isNotFound());
    }

    // ---------- restart ----------

    @Test
    void afterARestartBlocksReturnToTheirOriginalAddresses() throws Exception {
        Account alice = newUser("alice");
        long id = allocate(alice, 32);
        MemoryAllocation stored = allocationRepository.findById(id).orElseThrow();

        // A second service with an empty pool plays the part of the application after a restart
        CloudMemoryPool emptyPool = new CloudMemoryPool();
        emptyPool.addNode("node-1", 1024);
        emptyPool.addNode("node-2", 2048);
        emptyPool.addNode("node-3", 1024);
        CloudMemoryService restarted = new CloudMemoryService(emptyPool, allocationRepository, userRepository,
                grantRepository, crypto, keyVault, accessControl, securityLog);

        restarted.restoreSimulationFromDatabase();

        MemoryBlock block = emptyPool.memoryOf(stored.getNodeName()).blocks().stream()
                .filter(candidate -> candidate.startAddress() == stored.getStartAddress())
                .findFirst().orElseThrow();
        assertFalse(block.free());
        assertEquals(32, block.sizeKb());
        assertEquals(alice.username(), block.owner());
    }

    // ---------- helpers ----------

    private ResultActions call(HttpMethod method, String url, String token, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, url).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.content(body);
        }
        return mvc.perform(request);
    }

    private Account newUser(String prefix) throws Exception {
        String username = unique(prefix);
        call(HttpMethod.POST, "/api/auth/register", null, credentials(username, USER_PASSWORD))
                .andExpect(status().isCreated());
        return new Account(username, login(username, USER_PASSWORD));
    }

    private Account adminAccount() throws Exception {
        return new Account("admin", login("admin", ADMIN_PASSWORD));
    }

    private String login(String username, String password) throws Exception {
        String response = call(HttpMethod.POST, "/api/auth/login", null, credentials(username, password))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long allocate(Account account, int sizeKb) throws Exception {
        String response = call(HttpMethod.POST, "/api/allocations", account.token(), "{\"sizeKb\":" + sizeKb + "}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String credentials(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private String unique(String prefix) {
        return prefix + "_" + counter.incrementAndGet();
    }
}
