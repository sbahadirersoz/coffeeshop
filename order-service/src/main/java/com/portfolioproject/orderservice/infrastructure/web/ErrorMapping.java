package com.portfolioproject.orderservice.infrastructure.web;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.ErrorDetails;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ErrorMapping {

    private static final Map<String, HttpStatus> STATUS_BY_CODE = Map.of(
            "Order.Status.Invalid", HttpStatus.CONFLICT,
            "Order.NotFound", HttpStatus.NOT_FOUND,
            "Order.ConcurrentUpdate", HttpStatus.CONFLICT);

    public ResponseEntity<ProblemDetail> toResponse(ErrorDetails error) {
        HttpStatus status = STATUS_BY_CODE.getOrDefault(error.code(), HttpStatus.BAD_REQUEST);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, error.desc());
        problem.setProperty("code", error.code());
        return ResponseEntity.status(status).body(problem);
    }

    // thrown at commit when another request changed the same order first (@Version)
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> concurrentUpdate() {
        return toResponse(new ErrorDetails(
                "The order was changed by another request, reload and retry", "Order.ConcurrentUpdate"));
    }
}

