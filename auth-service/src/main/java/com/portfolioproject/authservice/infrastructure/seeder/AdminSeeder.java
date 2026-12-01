package com.portfolioproject.authservice.infrastructure.seeder;

import com.portfolioproject.authservice.application.commands.createstaff.CreateStaffUserCommand;
import com.portfolioproject.authservice.application.commands.createstaff.CreateStaffUserUseCase;
import com.portfolioproject.authservice.domain.repositories.SecurityUserRepository;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.RoleType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminSeeder  implements ApplicationRunner {

   private final CreateStaffUserUseCase createStaff;
    private final SecurityUserRepository repository;
    private final String username;
    private final String password;

    public AdminSeeder(CreateStaffUserUseCase createStaff, SecurityUserRepository repository, @Value("${admin.username}")String username, @Value("${admin.password}") String password) {
        this.createStaff = createStaff;
        this.repository = repository;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception
    {
        if (repository.existsByRole(RoleType.ADMIN)) return;
        var res  =  createStaff.execute(new CreateStaffUserCommand(username,password,RoleType.ADMIN));
        if (res.isFailure())    throw  new IllegalStateException(res.getError().code());

    }
}

