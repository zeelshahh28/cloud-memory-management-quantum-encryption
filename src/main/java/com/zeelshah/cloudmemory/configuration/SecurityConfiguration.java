package com.zeelshah.cloudmemory.configuration;

import com.zeelshah.cloudmemory.exception.CryptoOperationException;
import com.zeelshah.cloudmemory.security.KeyVault;
import com.zeelshah.cloudmemory.security.PostQuantumCrypto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Base64;

@Configuration
public class SecurityConfiguration {

    @Bean
    public PostQuantumCrypto postQuantumCrypto() {
        return new PostQuantumCrypto();
    }

    /** The master key comes from the environment. If it is missing or malformed the application refuses to start. */
    @Bean
    public KeyVault keyVault(@Value("${cloudmemory.security.master-key}") String base64MasterKey) {
        try {
            return new KeyVault(Base64.getDecoder().decode(base64MasterKey.trim()));
        } catch (IllegalArgumentException e) {
            throw new CryptoOperationException("The master key is not valid base64", e);
        }
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
