package com.portfolioproject.authservice.infrastructure;

import com.portfolioproject.authservice.application.commands.createstaff.CreateStaffUserUseCase;
import com.portfolioproject.authservice.domain.errors.AuthErrors;
import com.portfolioproject.authservice.domain.repositories.SecurityUserRepository;
import com.portfolioproject.authservice.infrastructure.seeder.AdminSeeder;
import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// Contract: if the first admin cannot be created (bad ADMIN_USERNAME / ADMIN_PASSWORD), startup must fail loudly.
@ExtendWith(MockitoExtension.class)
class AdminSeederTest {

    @Mock
    private CreateStaffUserUseCase createStaff;

    @Mock
    private SecurityUserRepository repository; // existsByRole -> false (unstubbed)

    @Test
    void seedFails_throws_soTheAppDoesNotStartWithoutAnAdmin() {
        when(createStaff.execute(any())).thenReturn(Result.failure(AuthErrors.PASSWORD_LEN_UNDER_MIN_VALUE));
        AdminSeeder seeder = new AdminSeeder(createStaff, repository, "admin01", "short");

        assertThatThrownBy(() -> seeder.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Auth.Password.Invalid");
    }
}
