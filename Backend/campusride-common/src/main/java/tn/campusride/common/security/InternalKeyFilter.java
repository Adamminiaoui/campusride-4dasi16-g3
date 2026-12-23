package tn.campusride.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.campusride.common.error.ApiErrors;

/** Protege /internal/** par la cle partagee X-Internal-Key. Sans cle configuree, tout appel interne est refuse. */
public class InternalKeyFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Internal-Key";
    private final byte[] expected;

    public InternalKeyFilter(String key) {
        this.expected = key == null ? new byte[0] : key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // servletPath + pathInfo : chemin deja decode et normalise, quel que soit le mapping du DispatcherServlet.
        String path = request.getServletPath() + (request.getPathInfo() == null ? "" : request.getPathInfo());
        return !(path + "/").startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expected.length == 0 || provided == null
                || !MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8))) {
            ApiErrors.write(response, HttpStatus.UNAUTHORIZED, "Cle interne X-Internal-Key absente ou invalide.");
            return;
        }
        chain.doFilter(request, response);
    }
}
