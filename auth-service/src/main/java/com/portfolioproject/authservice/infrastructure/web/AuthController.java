package com.portfolioproject.authservice.infrastructure.web;

import com.portfolioproject.authservice.application.commands.createstaff.CreateStaffUserCommand;
import com.portfolioproject.authservice.application.commands.createstaff.CreateStaffUserUseCase;
import com.portfolioproject.authservice.application.commands.login.LoginCommand;
import com.portfolioproject.authservice.application.commands.login.LoginCommandUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController()
@RequestMapping("/api/v1/auth")
public class AuthController 

{
    private final LoginCommandUseCase loginCommandUseCase;
    private final CreateStaffUserUseCase createStaffUserUseCase;
    private final ErrorMapping errorMapping;

    public AuthController(LoginCommandUseCase loginCommandUseCase, CreateStaffUserUseCase createStaffUserUseCase, ErrorMapping errorMapping) {
        this.loginCommandUseCase = loginCommandUseCase;
        this.createStaffUserUseCase = createStaffUserUseCase;
        this.errorMapping = errorMapping;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginCommand cmd  )
    {
        var result = loginCommandUseCase.execute(cmd);
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.ok(result.getValue());

    }

    @PostMapping("/users")
    public ResponseEntity<?> createUser(@RequestBody CreateStaffUserCommand cmd)
    {
        var result  =  createStaffUserUseCase.execute(cmd);
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.status(HttpStatus.CREATED).body(result.getValue());

    }
}
