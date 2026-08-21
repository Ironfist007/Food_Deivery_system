package com.fooddelivery.userservice.dto;

import com.fooddelivery.userservice.entity.Address;
import com.fooddelivery.userservice.entity.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class UserDto {

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class RegisterRequest {
        @NotBlank @Size(min = 2, max = 100)
        private String name;

        @NotBlank @Email
        private String email;

        @NotBlank @Size(min = 8, message = "Password must be at least 8 characters")
        private String password;

        private String phone;

        @Valid
        private AddressRequest address;   // optional at registration
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AddressRequest {
        private String label;       // HOME, WORK, OTHER

        @NotBlank private String street;
        @NotBlank private String city;
        private String state;
        @NotBlank private String pincode;
        private BigDecimal latitude;
        private BigDecimal longitude;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LoginRequest {
        @NotBlank @Email private String email;
        @NotBlank private String password;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class UpdateProfileRequest {
        @Size(min = 2, max = 100) private String name;
        private String phone;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class AddressResponse {
        private Long id;
        private String label;
        private String street;
        private String city;
        private String state;
        private String pincode;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private boolean isDefault;

        public static AddressResponse from(Address a) {
            return AddressResponse.builder()
                    .id(a.getId()).label(a.getLabel()).street(a.getStreet())
                    .city(a.getCity()).state(a.getState()).pincode(a.getPincode())
                    .latitude(a.getLatitude()).longitude(a.getLongitude())
                    .isDefault(a.isDefault()).build();
        }
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class UserResponse {
        private Long id;
        private String name;
        private String email;
        private String phone;
        private User.Role role;
        private List<AddressResponse> addresses;
        private LocalDateTime createdAt;

        public static UserResponse from(User user) {
            List<AddressResponse> addrs = user.getAddresses() == null ? List.of() :
                    user.getAddresses().stream().map(AddressResponse::from).toList();
            return UserResponse.builder()
                    .id(user.getId()).name(user.getName()).email(user.getEmail())
                    .phone(user.getPhone()).role(user.getRole())
                    .addresses(addrs).createdAt(user.getCreatedAt()).build();
        }
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class AuthResponse {
        private String token;
        private String tokenType;
        private UserResponse user;
    }
}
