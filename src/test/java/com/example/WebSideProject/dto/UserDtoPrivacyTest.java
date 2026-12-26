package com.example.WebSideProject.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserDtoPrivacyTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void subscriptionRequiresExplicitPrivacyConsent() {
        UserDto.RegisterRequest request = validRequest();
        request.setPrivacyConsent(false);

        assertThat(validator.validate(request))
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("privacyConsent"));
    }

    @Test
    void acceptedConsentPassesPrivacyValidation() {
        UserDto.RegisterRequest request = validRequest();
        request.setPrivacyConsent(true);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void aMissingOrUnsupportedWeatherLocationCannotBeSaved() {
        var signup = validRequest();
        signup.setPrivacyConsent(true);
        var update = new UserDto.UpdateLocationRequest();
        update.setEmail("qa@example.test");
        update.setLocationName("격자 시험");
        for (int[] grid : new int[][]{{149,253},{150,253},{149,254},{0,1},{1,0}}) {
            signup.setNx(grid[0]);
            update.setNx(grid[0]);
            signup.setNy(grid[1]);
            update.setNy(grid[1]);
            boolean valid = grid[0] == 149 && grid[1] == 253;
            assertThat(validator.validate(signup).isEmpty()).isEqualTo(valid);
            assertThat(validator.validate(update).isEmpty()).isEqualTo(valid);
        }
        assertThat(validator.validate(new UserDto.RegisterRequest()))
                .extracting(v -> v.getPropertyPath().toString()).contains("nx","ny","locationName");
    }

    private UserDto.RegisterRequest validRequest() {
        UserDto.RegisterRequest request = new UserDto.RegisterRequest();
        request.setName("사용자");
        request.setEmail("user@example.com");
        request.setLocationName("서울 중구");
        request.setNx(60);
        request.setNy(127);
        return request;
    }
}
