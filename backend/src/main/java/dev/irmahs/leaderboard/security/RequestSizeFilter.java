package dev.irmahs.leaderboard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.ContentCachingRequestWrapper;

/**
 * Refuses a request body over 1 MB. Spring reads a body whole, into memory, before it checks who may
 * send it, so without a limit a few large ones at once use all the memory there is. The biggest
 * the app takes is a 256 KB logo.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class RequestSizeFilter extends OncePerRequestFilter {

    private static final int MAX_BYTES = 1024 * 1024;
    private static final String LIMIT = "At most 1 MB a request";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            refuse(response);
            return;
        }
        // A chunked body doesn't say its size: it's counted as it's read.
        if (request.getHeader(HttpHeaders.TRANSFER_ENCODING) == null) {
            chain.doFilter(request, response);
            return;
        }
        try {
            chain.doFilter(new CountedRequest(request), response);
        } catch (ContentTooLargeException tooLarge) {
            // Read by another filter, such as Spring's for forms, before the app's error handling.
            refuse(response);
        }
    }

    private static void refuse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.CONTENT_TOO_LARGE.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"status\":413,\"title\":\"Content Too Large\",\"detail\":\"" + LIMIT + "\"}");
    }

    private static final class ContentTooLargeException extends ResponseStatusException {

        ContentTooLargeException() {
            super(HttpStatus.CONTENT_TOO_LARGE, LIMIT);
        }
    }

    /** Counts what is read of the body, through the copy Spring's wrapper keeps of it: 1 MB at most. */
    private static final class CountedRequest extends ContentCachingRequestWrapper {

        CountedRequest(HttpServletRequest request) {
            super(request, MAX_BYTES);
        }

        @Override
        protected void handleContentOverflow(int limit) {
            throw new ContentTooLargeException();
        }
    }
}
