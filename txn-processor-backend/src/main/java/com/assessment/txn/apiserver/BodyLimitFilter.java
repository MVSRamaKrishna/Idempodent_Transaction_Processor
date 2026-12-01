package com.assessment.txn.apiserver;

import com.assessment.txn.exception.PayloadTooLargeException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Rejects oversized bodies: by Content-Length up front, and by counting bytes for chunked uploads. */
public class BodyLimitFilter extends OncePerRequestFilter {
    private final int maxBytes;

    public BodyLimitFilter(int maxBytes) { this.maxBytes = maxBytes; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (req.getContentLengthLong() > maxBytes) {
            res.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            res.setContentType("application/json");
            res.getOutputStream().write("{\"code\":\"PAYLOAD_TOO_LARGE\",\"message\":\"request body too large\"}".getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(new LimitedRequest(req, maxBytes), res);
    }

    private static final class LimitedRequest extends HttpServletRequestWrapper {
        private final int max;
        LimitedRequest(HttpServletRequest request, int max) { super(request); this.max = max; }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            ServletInputStream in = super.getInputStream();
            return new ServletInputStream() {
                private long count;
                @Override public int read() throws IOException {
                    int b = in.read();
                    if (b >= 0 && ++count > max) throw new PayloadTooLargeException();
                    return b;
                }
                @Override public int read(byte[] buf, int off, int len) throws IOException {
                    int n = in.read(buf, off, len);
                    if (n > 0) { count += n; if (count > max) throw new PayloadTooLargeException(); }
                    return n;
                }
                @Override public boolean isFinished() { return in.isFinished(); }
                @Override public boolean isReady() { return in.isReady(); }
                @Override public void setReadListener(ReadListener l) { in.setReadListener(l); }
            };
        }
    }
}
