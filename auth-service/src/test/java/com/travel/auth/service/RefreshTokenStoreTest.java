package com.travel.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.auth.viewmodel.AuthTokenVm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private SetOperations<String, String> setOperations;

    private RefreshTokenStore store;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
        store = new RefreshTokenStore(redisTemplate, new ObjectMapper());
    }

    @Test
    void issue_storesTokenAndUserReverseIndex() {
        UUID userId = UUID.randomUUID();
        String raw = store.issue(userId);

        assertThat(raw).isNotBlank();
        String hash = RefreshTokenStore.sha256Hex(raw);
        verify(valueOperations).set(eq("auth:refresh:" + hash), eq(userId.toString()), any(Duration.class));
        verify(setOperations).add("auth:user-refresh:" + userId, hash);
    }

    @Test
    void graceCache_returnsRotatedPairWithinWindow() throws Exception {
        AuthTokenVm pair = AuthTokenVm.builder()
                .accessToken("next-access")
                .refreshToken("next-refresh")
                .tokenType("Bearer")
                .expiresIn(900L)
                .build();
        String oldToken = "old-refresh-token";
        String expectedJson = new ObjectMapper().writeValueAsString(pair);
        String graceKey = "auth:refresh:grace:" + RefreshTokenStore.sha256Hex(oldToken);

        store.cacheGraceRotatedPair(oldToken, pair);
        verify(valueOperations).set(eq(graceKey), eq(expectedJson), eq(Duration.ofSeconds(5)));

        when(valueOperations.get(graceKey)).thenReturn(expectedJson);
        Optional<AuthTokenVm> recovered = store.getGraceRotatedPair(oldToken);
        assertThat(recovered).isPresent();
        assertThat(recovered.get().getAccessToken()).isEqualTo("next-access");
        assertThat(recovered.get().getRefreshToken()).isEqualTo("next-refresh");
    }

    @Test
    void revokeAllForUser_deletesAllActiveAndGraceTokens() {
        UUID userId = UUID.randomUUID();
        when(setOperations.members("auth:user-refresh:" + userId)).thenReturn(Set.of("h1", "h2"));

        store.revokeAllForUser(userId);

        verify(redisTemplate).delete(argThat((Collection<String> keys) ->
                keys.contains("auth:refresh:h1")
                        && keys.contains("auth:refresh:grace:h1")
                        && keys.contains("auth:refresh:h2")
                        && keys.contains("auth:refresh:grace:h2")
                        && keys.contains("auth:user-refresh:" + userId)
        ));
    }
}
