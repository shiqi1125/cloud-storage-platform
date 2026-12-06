package com.cloudstore.auth.service;

import com.cloudstore.auth.config.AuthProperties;
import com.cloudstore.common.web.ApiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Counts failed logins per account in Redis and locks the account for a
 * while after too many failures, which slows down password guessing across
 * all gateway replicas.
 */
@Component
public class LoginThrottle {

    private final StringRedisTemplate redis;
    private final AuthProperties props;

    public LoginThrottle(StringRedisTemplate redis, AuthProperties props) {
        this.redis = redis;
        this.props = props;
    }

    public void checkAllowed(String email) {
        String count = redis.opsForValue().get(key(email));
        if (count != null && Integer.parseInt(count) >= props.maxFailedLogins()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "locked",
                    "too many failed attempts, try again later");
        }
    }

    public void recordFailure(String email) {
        String k = key(email);
        Long n = redis.opsForValue().increment(k);
        if (n != null && n == 1) {
            redis.expire(k, props.lockout());
        }
    }

    public void reset(String email) {
        redis.delete(key(email));
    }

    private static String key(String email) {
        return "login-failures:" + email.toLowerCase();
    }
}
