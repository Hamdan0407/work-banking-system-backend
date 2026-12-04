package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiRequestSizeFilterTest {
    private final ApiRequestSizeFilter filter = new ApiRequestSizeFilter();

    @Test void rejectsOversizedApiBodyBeforeApplicationCode() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/me");
        request.setContent(new byte[(int) ApiRequestSizeFilter.MAX_BODY_BYTES + 1]);
        var response = new MockHttpServletResponse();
        var chain = mock(jakarta.servlet.FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(413, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test void rejectsOversizedChunkedBodyWithoutDeclaredLength() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/me") {
            @Override public long getContentLengthLong() { return -1; }
        };
        request.addHeader("Transfer-Encoding", "chunked");
        request.setContent(new byte[(int) ApiRequestSizeFilter.MAX_BODY_BYTES + 1]);
        var response = new MockHttpServletResponse();
        var chain = mock(jakarta.servlet.FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(413, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test void rejectsOversizedUnknownLengthBodyWithoutTransferEncoding() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/me") {
            @Override public long getContentLengthLong() { return -1; }
        };
        request.setContent(new byte[(int) ApiRequestSizeFilter.MAX_BODY_BYTES + 1]);
        var response = new MockHttpServletResponse();
        var chain = mock(jakarta.servlet.FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(413, response.getStatus());
        verifyNoInteractions(chain);
    }
}
