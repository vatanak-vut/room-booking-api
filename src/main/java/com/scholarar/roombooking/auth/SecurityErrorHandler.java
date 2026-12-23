package com.scholarar.roombooking.auth;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Security errors happen before any controller, so we pass them to GlobalExceptionHandler for the same JSON.
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final HandlerExceptionResolver resolver;

    public SecurityErrorHandler(HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    // 401, or 403 USER_INACTIVE for a switched-off account
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex) {
        ApiException error = ex instanceof DisabledException
                ? new ApiException(ErrorCode.USER_INACTIVE, "This account is switched off.")
                : new ApiException(ErrorCode.UNAUTHORIZED, "Log in first. Your token is missing, invalid or expired.");
        resolver.resolveException(request, response, null, error);
    }

    // 403: logged in, but the role isn't allowed
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex) {
        resolver.resolveException(request, response, null,
                new ApiException(ErrorCode.FORBIDDEN, "You don't have permission to do this."));
    }
}
