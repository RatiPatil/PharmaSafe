package com.pharmasafe.service;

import com.pharmasafe.dto.LoginRequestDto;
import com.pharmasafe.dto.UserResponseDto;
import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

@Service
public class AuthenticationService {
    @org.springframework.beans.factory.annotation.Autowired(required=false) private com.pharmasafe.processing.ProcessingMemberRepository processingMembers;

    private static final Logger log = LoggerFactory.getLogger(AuthenticationService.class);
    private static final int MAX_FAILED_ATTEMPTS = 3;

    /** Lock accounts after three consecutive failed attempts; recovery is administrator-approved. */
    public static final boolean ACCOUNT_LOCKOUT_ENABLED = true;

    // Pre-computed BCrypt hash used for timing attack defense when username is not found
    private static final String DUMMY_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoO.6VupF1Hk/uYt1l585e1p9/5k6X.fS2";

    @org.springframework.beans.factory.annotation.Autowired(required=false) private com.pharmasafe.placement.PlacementAccess placementAccess;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private com.pharmasafe.placement.PlacementCredentials placementCredentials;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final SecurityContextRepository securityContextRepository;

    public AuthenticationService(UserRepository userRepository,
                                 PasswordEncoder passwordEncoder,
                                 AuditService auditService,
                                 SecurityContextRepository securityContextRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.securityContextRepository = securityContextRepository;
    }

    /**
     * Authenticates user against PostgreSQL with row-level pessimistic locking
     * to eliminate concurrent race conditions on the 3-attempt lockout threshold.
     */
    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public UserResponseDto login(LoginRequestDto request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String clientIp = getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");

        if (request.getUsername() == null || request.getUsername().trim().isEmpty() ||
            request.getPassword() == null || request.getPassword().isEmpty()) {
            auditService.logEvent("LOGIN_FAILED", "anonymous", clientIp, userAgent, "FAILURE", "Missing username or password");
            throw new BadCredentialsException("Invalid username or password");
        }

        if("PLACEMENT_STUDENT".equals(request.getLoginPortal())){
            if(placementCredentials==null||request.getApplicationRole()!=null||request.getLoginMode()!=null)throw new BadCredentialsException("Invalid placement login");
            var login=placementCredentials.authenticate(request.getUsername(),request.getPassword(),clientIp);
            var user=login.user();
            var auth=new UsernamePasswordAuthenticationToken(user.getUsername(),null,java.util.List.of(new SimpleGrantedAuthority(com.pharmasafe.placement.PlacementCredentials.AUTHORITY)));
            var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(auth);SecurityContextHolder.setContext(context);
            httpRequest.getSession(true);httpRequest.changeSessionId();
            httpRequest.getSession().setAttribute("PHARMASAFE_AUTH_VERSION",user.getAuthVersion());
            httpRequest.getSession().setAttribute("PHARMASAFE_PLACEMENT_REVISION",login.revision());
            securityContextRepository.saveContext(context,httpRequest,httpResponse);
            auditService.logEvent("PLACEMENT_LOGIN_SUCCESS",user.getUsername(),clientIp,userAgent,"SUCCESS","Placement credential login");
            var dto=response(user);dto.setRole(com.pharmasafe.placement.PlacementCredentials.AUTHORITY);return dto;
        }
        String normalizedUsername = request.getUsername().trim().toLowerCase();

        // Row-level lock (SELECT ... FOR UPDATE) to serialize concurrent login attempts
        String loginName = normalizedUsername;
        if (normalizedUsername.contains("@")) loginName = userRepository.findByEmailIgnoreCase(normalizedUsername)
                .map(User::getUsername).orElse(normalizedUsername);
        if (normalizedUsername.matches("(?:st-[0-9]{6,18}|[a-z0-9][a-z0-9-]{2,15}-[0-9]{4,15})")) loginName = userRepository.findStudentLoginName(normalizedUsername)
                .orElse(loginName);
        Optional<User> userOpt = userRepository.findByUsernameForUpdate(loginName);
        normalizedUsername = loginName.length() > 64 ? "unknown-account" : loginName;

        if (userOpt.isEmpty()) {
            log.warn("Auth diagnostic: user '{}' exists=false", normalizedUsername);
            // Constant-time execution to prevent timing attacks
            passwordEncoder.matches(request.getPassword(), DUMMY_HASH);
            auditService.logEvent("LOGIN_FAILED", normalizedUsername, clientIp, userAgent, "FAILURE", "Unknown user or bad credentials");
            throw new BadCredentialsException("Invalid username or password");
        }

        User user = userOpt.get();
        log.info("Auth diagnostic: user '{}' exists=true, enabled={}, locked={}, failedAttempts={}",
                normalizedUsername, user.isEnabled(), user.isLocked(), user.getFailedLoginAttempts());

        /*
         * Account Lockout Verification:
         * When ACCOUNT_LOCKOUT_ENABLED is true, locked accounts are rejected immediately.
         * In development mode (ACCOUNT_LOCKOUT_ENABLED = false), this check is bypassed so
         * that accounts marked as locked can authenticate if valid credentials are provided.
         */
        if (ACCOUNT_LOCKOUT_ENABLED && user.isLocked()) {
            auditService.logEvent("LOGIN_FAILED", normalizedUsername, clientIp, userAgent, "FAILURE", "Account is locked");
            throw new LockedException("Account is locked due to consecutive failed login attempts. Please contact an administrator.");
        }

        if (!user.isEnabled() || !user.isApproved() || !com.pharmasafe.administration.AdminScope.loginRole(user.getRole()) || (com.pharmasafe.administration.AdminScope.SCOPED_ADMIN.equals(user.getRole()) && adminAssignments.findByAdministratorId(user.getId()).isEmpty())) {
            auditService.logEvent("LOGIN_FAILED", normalizedUsername, clientIp, userAgent, "FAILURE", "Account is disabled");
            throw new DisabledException("Account is inactive. Please contact an administrator.");
        }

        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), user.getPasswordHash());
        log.info("Auth diagnostic: user '{}' password verification={}",
                normalizedUsername, passwordMatches ? "SUCCESS" : "FAILED");

        if (!passwordMatches) {
            int newAttempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(newAttempts);

            if (ACCOUNT_LOCKOUT_ENABLED && newAttempts >= MAX_FAILED_ATTEMPTS) {
                user.setLocked(true);
                user.setLockedAt(Instant.now());
                userRepository.save(user);

                auditService.logEvent("ACCOUNT_LOCKED", normalizedUsername, clientIp, userAgent, "WARNING",
                        "Account locked after " + MAX_FAILED_ATTEMPTS + " consecutive failed attempts");
                throw new LockedException("Account has been locked due to 3 consecutive failed login attempts. Please contact an administrator.");
            } else {
                userRepository.save(user);
                auditService.logEvent("LOGIN_FAILED", normalizedUsername, clientIp, userAgent, "FAILURE",
                        "Invalid credentials, attempt " + newAttempts + " of " + MAX_FAILED_ATTEMPTS);
                throw new BadCredentialsException("Invalid username or password");
            }
        }

        if("ROLE_MEDICAL_TEAM_LEAD".equals(user.getRole())&&medicalTeams!=null&&medicalTeams.findByLeadId(user.getId()).filter(t->t.active).isEmpty())throw new org.springframework.security.access.AccessDeniedException("Medical team is inactive");
        if(placementAccess!=null&&!placementAccess.enabled(user))throw new org.springframework.security.access.AccessDeniedException("Placement access is inactive");
        if(educationAccess!=null&&!educationAccess.enabled(user))throw new org.springframework.security.access.AccessDeniedException("College or administrator access is inactive");
        if(request.getLoginPortal()!=null){
            if(request.getApplicationRole()!=null||request.getLoginMode()!=null)throw new IllegalArgumentException("Choose one login flow");
            boolean college="ROLE_COLLEGE_ADMIN".equals(user.getRole());
            boolean matchesPortal=switch(request.getLoginPortal()){
              case "COLLEGE_ADMIN" -> college;
              case "PLACEMENT_OFFICER" -> "ROLE_PLACEMENT_OFFICER".equals(user.getRole());
              case "PLACEMENT_RECRUITER" -> "ROLE_RECRUITER".equals(user.getRole());
              case "USER" -> !college && !java.util.Set.of("ROLE_PLACEMENT_OFFICER","ROLE_RECRUITER").contains(user.getRole());
              default -> false;
            };
            if(!matchesPortal){
                auditService.logEvent("LOGIN_PORTAL_DENIED",normalizedUsername,clientIp,userAgent,"DENIED","Account does not match selected login flow");
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,college?"Use College Administration Login for this account.":java.util.Set.of("ROLE_PLACEMENT_OFFICER","ROLE_RECRUITER").contains(user.getRole())?"Use Careers & placement login for this account.":"Use User Login for this account.");
            }
        }
        // A role portal restricts sign-in; it never grants the requested role.
        if(request.getApplicationRole()!=null||request.getLoginMode()!=null){
            String role=request.getApplicationRole(),mode=request.getLoginMode();
            if(!AccessRoleCatalog.FIELDS.containsKey(role==null?"":role)||!java.util.Set.of("USER","ROLE_ADMIN","TEAM_LEAD").contains(mode==null?"":mode))throw new IllegalArgumentException("Choose a supported role and sign-in tab");
            boolean allowed="TEAM_LEAD".equals(mode)?(("ROLE_CASE_PROCESSOR".equals(role)&&"ROLE_CASE_TEAM_LEAD".equals(user.getRole()))||("ROLE_MEDICAL_REVIEWER".equals(role)&&"ROLE_MEDICAL_TEAM_LEAD".equals(user.getRole()))):"USER".equals(mode)?role.equals(com.pharmasafe.administration.AdminScope.canonical(user.getRole())):com.pharmasafe.administration.AdminScope.SCOPED_ADMIN.equals(user.getRole())&&adminAssignments.findByAdministratorId(user.getId()).map(a->role.equals(a.applicationRole)).orElse(false);
            if(!allowed){auditService.logEvent("LOGIN_PORTAL_DENIED",normalizedUsername,clientIp,userAgent,"DENIED","Account does not match the selected role portal");throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"This account is not assigned to the selected role and login tab. Choose the matching role or use general sign in.");}
        }

        // On successful authentication: reset failed attempt counter, auto-clear any residual locked status, and update last login timestamp
        user.setFailedLoginAttempts(0);
        if (user.isLocked()) {
            user.setLocked(false);
            user.setLockedAt(null);
            log.info("Auto-cleared residual locked flag on successful login for user '{}'", normalizedUsername);
        }
        user.setLastSuccessfulLoginAt(Instant.now());
        userRepository.save(user);

        auditService.logEvent("LOGIN_SUCCESS", normalizedUsername, clientIp, userAgent, "SUCCESS", "User logged in successfully");

        // Establish Spring Security Context and attach to current HTTP Session
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user.getUsername(),
                null,
                com.pharmasafe.administration.AdminScope.authorities(user.getRole())
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        httpRequest.getSession(true);
        httpRequest.changeSessionId();
        httpRequest.getSession(true).setAttribute("PHARMASAFE_AUTH_VERSION", user.getAuthVersion());
        httpRequest.getSession().removeAttribute("PHARMASAFE_PLACEMENT_REVISION");
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        return response(user);
    }

    public void logout(HttpServletRequest request, HttpServletResponse response) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal()))
                ? auth.getName() : "anonymous";
        String clientIp = getClientIp(request);
        String userAgent = request.getHeader("User-Agent");

        auditService.logEvent("LOGOUT", username, clientIp, userAgent, "SUCCESS", "User logged out");

        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    @org.springframework.beans.factory.annotation.Autowired private com.pharmasafe.administration.RoleAdminAssignmentRepository adminAssignments;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private com.pharmasafe.education.EducationAccess educationAccess;
    @org.springframework.beans.factory.annotation.Autowired private com.pharmasafe.medicalteam.MedicalMemberRepository medicalMembers;
    @org.springframework.beans.factory.annotation.Autowired private com.pharmasafe.medicalteam.MedicalTeamRepository medicalTeams;
    private UserResponseDto response(User user){var dto=UserResponseDto.fromEntity(user);if(processingMembers!=null&&"ROLE_CASE_PROCESSOR".equals(com.pharmasafe.administration.AdminScope.canonical(user.getRole())))processingMembers.findByUserId(user.getId()).stream().filter(m->"ACTIVE".equals(m.status)).findFirst().ifPresent(m->dto.setProcessingTeamId(m.team.id));if("ROLE_MEDICAL_REVIEWER".equals(user.getRole())&&medicalMembers!=null)medicalMembers.findByUserId(user.getId()).stream().filter(m->"ACTIVE".equals(m.status)&&m.team.active).findFirst().ifPresent(m->dto.setMedicalTeamId(m.team.id));if("ROLE_MEDICAL_TEAM_LEAD".equals(user.getRole()))dto.setManagedRole("ROLE_MEDICAL_REVIEWER");if("ROLE_CASE_TEAM_LEAD".equals(user.getRole()))dto.setManagedRole("ROLE_CASE_PROCESSOR");if(adminAssignments!=null&&com.pharmasafe.administration.AdminScope.SCOPED_ADMIN.equals(user.getRole()))adminAssignments.findByAdministratorId(user.getId()).ifPresent(a->dto.setManagedRole(a.applicationRole));return dto;}
    @Transactional(readOnly = true)
    public UserResponseDto getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }

        String username = auth.getName().trim().toLowerCase();
        return userRepository.findByUsername(username)
                .map(u->{var dto=response(u);if(auth.getAuthorities().stream().anyMatch(x->x.getAuthority().equals(com.pharmasafe.placement.PlacementCredentials.AUTHORITY)))dto.setRole(com.pharmasafe.placement.PlacementCredentials.AUTHORITY);return dto;})
                .orElse(null);
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
