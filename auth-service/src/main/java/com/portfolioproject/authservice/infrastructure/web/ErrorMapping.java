package com.portfolioproject.authservice.infrastructure.web;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.ErrorDetails;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ErrorMapping {

    private static final Map<String, HttpStatus> STATUS_BY_CODE = Map.of(
            "Auth.Credentials.BadCredentials", HttpStatus.UNAUTHORIZED,
            "Auth.Username.Exists", HttpStatus.CONFLICT,
            "Auth.Username.Invalid", HttpStatus.BAD_REQUEST,
            "Auth.Password.Invalid", HttpStatus.BAD_REQUEST,
            "Auth.Role.Required", HttpStatus.BAD_REQUEST
    );

    public ResponseEntity<ProblemDetail> toResponse(ErrorDetails error) {
        HttpStatus status = STATUS_BY_CODE.getOrDefault(error.code(), HttpStatus.BAD_REQUEST);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, error.desc());
        problem.setProperty("code", error.code());
        return ResponseEntity.status(status).body(problem);
    }
}
