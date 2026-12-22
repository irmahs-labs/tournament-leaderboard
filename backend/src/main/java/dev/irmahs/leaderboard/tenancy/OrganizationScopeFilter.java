package dev.irmahs.leaderboard.tenancy;

import dev.irmahs.leaderboard.organizations.Organization;
import dev.irmahs.leaderboard.organizations.OrganizationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher.MatchResult;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts a request for /api/orgs/{slug}/… in that organisation's scope. An unknown or suspended
 * slug gets no scope: the controller answers 404 for it anyway.
 */
@Component
class OrganizationScopeFilter extends OncePerRequestFilter {

    /** Matched as the controllers' addresses are, so an encoded one (/%61pi/orgs/…) counts too. */
    private static final RequestMatcher ORGANIZATION_ADDRESS =
            PathPatternRequestMatcher.withDefaults().matcher("/api/orgs/{slug}/**");

    private final OrganizationService organizations;

    OrganizationScopeFilter(OrganizationService organizations) {
        this.organizations = organizations;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        MatchResult address = ORGANIZATION_ADDRESS.matcher(request);
        if (address.isMatch()) {
            organizations
                    .findActive(address.getVariables().get("slug"))
                    .map(Organization::getId)
                    .ifPresent(OrganizationScope::enter);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            OrganizationScope.leave();
        }
    }
}
