package com.cloudstore.upload.store;

import com.cloudstore.upload.domain.PartInfo;
import com.cloudstore.upload.domain.UploadSession;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Upload sessions in Redis. Keys:
 * <pre>
 *   upload:{id}                 session JSON, expires with the session
 *   upload:{id}:parts           hash partNumber -> PartInfo JSON
 *   upload:{id}:result          registered file JSON once completed
 *   upload:user:{userId}        set of the user's open upload ids
 *   upload:hash:{tenant}:{sha}  open upload id for that content
 * </pre>
 * Any replica can serve any request of an upload, which is what makes
 * uploads resumable across pod restarts and load-balancer hops.
 */
@Component
public class UploadSessionStore {

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public UploadSessionStore(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    public void create(UploadSession s) {
        Duration ttl = ttl(s);
        redis.opsForValue().set(key(s.uploadId()), write(s), ttl);
        redis.opsForSet().add(userKey(s.userId()), s.uploadId().toString());
        redis.expire(userKey(s.userId()), ttl);
        redis.opsForValue().set(hashKey(s.tenantId(), s.sha256()), s.uploadId().toString(), ttl);
    }

    public void update(UploadSession s) {
        redis.opsForValue().set(key(s.uploadId()), write(s), ttl(s));
    }

    public Optional<UploadSession> find(UUID uploadId) {
        String v = redis.opsForValue().get(key(uploadId));
        return v == null ? Optional.empty() : Optional.of(read(v, UploadSession.class));
    }

    public Optional<UUID> findOpenByHash(UUID tenantId, String sha256) {
        String v = redis.opsForValue().get(hashKey(tenantId, sha256));
        return Optional.ofNullable(v).map(UUID::fromString);
    }

    public Set<String> openUploadIds(UUID userId) {
        Set<String> ids = redis.opsForSet().members(userKey(userId));
        return ids == null ? Set.of() : ids;
    }

    public void putPart(UploadSession s, PartInfo part) {
        String k = partsKey(s.uploadId());
        redis.opsForHash().put(k, Integer.toString(part.partNumber()), write(part));
        redis.expire(k, ttl(s));
    }

    public Map<Integer, PartInfo> parts(UUID uploadId) {
        Map<Integer, PartInfo> out = new TreeMap<>();
        redis.opsForHash().entries(partsKey(uploadId))
                .forEach((k, v) -> out.put(Integer.parseInt((String) k), read((String) v, PartInfo.class)));
        return out;
    }

    public void saveResult(UploadSession s, Map<String, Object> file) {
        redis.opsForValue().set(resultKey(s.uploadId()), write(file), Duration.ofHours(1));
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> result(UUID uploadId) {
        String v = redis.opsForValue().get(resultKey(uploadId));
        return v == null ? Optional.empty() : Optional.of(read(v, Map.class));
    }

    /** Removes the open-upload indexes; the session itself expires on its own. */
    public void close(UploadSession s) {
        redis.opsForSet().remove(userKey(s.userId()), s.uploadId().toString());
        String hk = hashKey(s.tenantId(), s.sha256());
        if (s.uploadId().toString().equals(redis.opsForValue().get(hk))) {
            redis.delete(hk);
        }
        redis.delete(partsKey(s.uploadId()));
    }

    private static Duration ttl(UploadSession s) {
        Duration d = Duration.between(Instant.now(), s.expiresAt());
        return d.isNegative() || d.isZero() ? Duration.ofSeconds(1) : d;
    }

    private String write(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private <T> T read(String s, Class<T> type) {
        try {
            return json.readValue(s, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String key(UUID id) {
        return "upload:" + id;
    }

    private static String partsKey(UUID id) {
        return "upload:" + id + ":parts";
    }

    private static String resultKey(UUID id) {
        return "upload:" + id + ":result";
    }

    private static String userKey(UUID userId) {
        return "upload:user:" + userId;
    }

    private static String hashKey(UUID tenantId, String sha256) {
        return "upload:hash:" + tenantId + ":" + sha256;
    }
}
