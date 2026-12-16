package com.rajkumar.shoe;

import com.rajkumar.shoe.config.StaticDataConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RateLimitFilterTest {
    @Test
    void appliesSeparateLimitsToLoginAndRegistration() throws Exception {
        StaticDataConfig config = mock(StaticDataConfig.class);
        when(config.rateLimit(anyString(), anyInt())).thenAnswer(invocation -> invocation.getArgument(1));
        RateLimitFilter filter = new RateLimitFilter(config, new RateLimitService());
        AtomicInteger passedThrough = new AtomicInteger();

        for (int attempt = 0; attempt < 10; attempt++) {
            MockHttpServletResponse response = invoke(filter, "/api/auth/login", passedThrough);
            assertEquals(200, response.getStatus());
        }
        MockHttpServletResponse blocked = invoke(filter, "/api/auth/login", passedThrough);
        assertEquals(429, blocked.getStatus());

        MockHttpServletResponse registration = invoke(filter, "/api/auth/register", passedThrough);
        assertEquals(200, registration.getStatus());
        assertEquals(11, passedThrough.get());
    }

    private static MockHttpServletResponse invoke(RateLimitFilter filter, String path,
            AtomicInteger passedThrough) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRequestURI(path);
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            passedThrough.incrementAndGet();
            ((MockHttpServletResponse) servletResponse).setStatus(200);
        });
        return response;
    }
}
