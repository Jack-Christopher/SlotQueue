package com.slotqueue.tenant;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import java.io.IOException;

@Component
public class TenantContextFilter implements Filter {

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        String slug = extractSlug(request);
        try {
            chain.doFilter(req, res);
        } finally {
            // GUC se gestiona por transacción en el servicio, no se fuga acá
        }
    }

    private String extractSlug(HttpServletRequest request) {
        String path = request.getRequestURI();
        int i = path.indexOf("/public/");
        if (i < 0) return null;
        String rest = path.substring(i + 8);
        int j = rest.indexOf('/');
        return j > 0 ? rest.substring(0, j) : rest;
    }
}
