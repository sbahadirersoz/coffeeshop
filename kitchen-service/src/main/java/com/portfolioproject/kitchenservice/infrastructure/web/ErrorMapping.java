package com.portfolioproject.kitchenservice.infrastructure.web;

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
            "Kitchen.Ticket.NotFound", HttpStatus.NOT_FOUND,
            "Kitchen.Ticket.Status.Invalid", HttpStatus.CONFLICT,
            "Kitchen.ConcurrentUpdate", HttpStatus.CONFLICT);

    public ResponseEntity<ProblemDetail> toResponse(ErrorDetails error) {
        HttpStatus status = STATUS_BY_CODE.getOrDefault(error.code(), HttpStatus.BAD_REQUEST);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, error.desc());
        problem.setProperty("code", error.code());
        return ResponseEntity.status(status).body(problem);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> concurrentUpdate() {
        return toResponse(new ErrorDetails(
                "The kitchen was changed by another request, reload and retry", "Kitchen.ConcurrentUpdate"));
    }
}
