package com.pharmasafe.security;

import com.pharmasafe.repository.UserRepository;
import com.pharmasafe.service.AuthenticationService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

/** Invalidates application-issued sessions after role/password/status changes. */
public class CurrentAccountFilter extends OncePerRequestFilter {
    private final UserRepository users;
    private final com.pharmasafe.placement.PlacementCredentials placement;
    public CurrentAccountFilter(UserRepository users,com.pharmasafe.placement.PlacementCredentials placement) { this.users = users; this.placement=placement; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        if (request.getRequestURI().equals("/api/auth/login")) { chain.doFilter(request,response); return; }
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var session = request.getSession(false);
        // Our login service issues a String principal. Other authentication providers retain their own lifecycle.
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && session != null && (auth.getPrincipal() instanceof String
                    || session.getAttribute("PHARMASAFE_AUTH_VERSION") != null)) {
            var current = users.findByUsername(auth.getName());
            Object version = session.getAttribute("PHARMASAFE_AUTH_VERSION");
            boolean careers=auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals(com.pharmasafe.placement.PlacementCredentials.AUTHORITY));
            Object placementRevision=session.getAttribute("PHARMASAFE_PLACEMENT_REVISION");
            boolean valid = current.isPresent() && current.get().isEnabled() && current.get().isApproved()
                    && (!AuthenticationService.ACCOUNT_LOCKOUT_ENABLED || !current.get().isLocked())
                    && (careers ? "ROLE_STUDENT".equals(current.get().getRole()) && placementRevision instanceof Number && placement.sessionValid(current.get().getId(),((Number)placementRevision).longValue()) : auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(current.get().getRole())))
                    && version instanceof Number && ((Number) version).longValue() == current.get().getAuthVersion();
            if (!valid) {
                session.invalidate();
                SecurityContextHolder.clearContext();
                response.setStatus(401);
                response.setContentType("application/json");
                response.getWriter().write("{\"message\":\"Your session has expired or your account access changed. Sign in again.\",\"code\":\"SESSION_EXPIRED\"}");
                return;
            }
        }
        if(auth!=null && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals(com.pharmasafe.placement.PlacementCredentials.AUTHORITY))){
            String path=request.getRequestURI();
            if(!path.startsWith("/api/placement/")&&!java.util.Set.of("/api/auth/me","/api/auth/logout","/api/auth/csrf").contains(path)&&!path.startsWith("/api/health")&&!path.startsWith("/actuator")&&!path.equals("/error")){response.setStatus(403);response.setContentType("application/json");response.getWriter().write("{\"message\":\"Placement credentials cannot access academic workspaces\"}");return;}
        }
        chain.doFilter(request, response);
    }
}
