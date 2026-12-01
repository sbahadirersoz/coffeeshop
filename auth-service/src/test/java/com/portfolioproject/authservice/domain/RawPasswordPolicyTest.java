package com.portfolioproject.authservice.domain;

import com.portfolioproject.authservice.domain.errors.AuthErrors;
import com.portfolioproject.authservice.domain.service.RawPasswordPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

// Contract: a raw password must be 8-64 characters AND at most 72 UTF-8 bytes (BCrypt rejects longer input).
class RawPasswordPolicyTest {

    @ParameterizedTest
    @ValueSource(ints = {8, 12, 13, 64})
    void validate_8to64_succeeds(int length) {
        assertThat(RawPasswordPolicy.validate("a".repeat(length)).isSuccess()).isTrue();
    }

    @Test
    void validate_7_failsWithUnderMin() {
        assertThat(RawPasswordPolicy.validate("a".repeat(7)).getError())
                .isEqualTo(AuthErrors.PASSWORD_LEN_UNDER_MIN_VALUE);
    }

    @Test
    void validate_65_failsWithOverMax() {
        assertThat(RawPasswordPolicy.validate("a".repeat(65)).getError())
                .isEqualTo(AuthErrors.PASSWORD_LEN_OVER_MAX_VALUE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "        "})
    void validate_nullOrBlank_failsWithEmpty(String value) {
        assertThat(RawPasswordPolicy.validate(value).getError()).isEqualTo(AuthErrors.PASSWORD_IS_EMPTY);
    }

    @Test
    void validate_64charsButOver72Bytes_failsWithOverMax() {
        // 40 x 'ş' = 40 characters but 80 bytes in UTF-8
        assertThat(RawPasswordPolicy.validate("ş".repeat(40)).getError())
                .isEqualTo(AuthErrors.PASSWORD_LEN_OVER_MAX_VALUE);
    }
}
