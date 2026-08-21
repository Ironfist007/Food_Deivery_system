package com.fooddelivery.userservice.service;

import com.fooddelivery.userservice.dto.UserDto.*;
import com.fooddelivery.userservice.entity.Address;
import com.fooddelivery.userservice.entity.User;
import com.fooddelivery.userservice.exception.EmailAlreadyExistsException;
import com.fooddelivery.userservice.exception.UserNotFoundException;
import com.fooddelivery.userservice.repository.AddressRepository;
import com.fooddelivery.userservice.repository.UserRepository;
import com.fooddelivery.userservice.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("Email already registered: " + request.getEmail());
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .role(User.Role.CUSTOMER)
                .active(true)
                .build();

        user = userRepository.save(user);

        // Save address if provided at registration
        if (request.getAddress() != null) {
            AddressRequest ar = request.getAddress();
            Address address = Address.builder()
                    .user(user)
                    .label(ar.getLabel() != null ? ar.getLabel() : "HOME")
                    .street(ar.getStreet())
                    .city(ar.getCity())
                    .state(ar.getState())
                    .pincode(ar.getPincode())
                    .latitude(ar.getLatitude())
                    .longitude(ar.getLongitude())
                    .isDefault(true)
                    .build();
            addressRepository.save(address);
            user.getAddresses().add(address);
        }

        log.info("Registered user id={} email={}", user.getId(), user.getEmail());
        String token = jwtUtils.generateToken(user.getEmail(), user.getRole().name(), user.getId());
        return AuthResponse.builder().token(token).tokenType("Bearer")
                .user(UserResponse.from(user)).build();
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword()))
            throw new BadCredentialsException("Invalid credentials");
        if (!user.isActive())
            throw new BadCredentialsException("Account is disabled");

        String token = jwtUtils.generateToken(user.getEmail(), user.getRole().name(), user.getId());
        return AuthResponse.builder().token(token).tokenType("Bearer")
                .user(UserResponse.from(user)).build();
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        User user = findById(userId);
        // eagerly load addresses
        user.getAddresses().size();
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findById(userId);
        if (request.getName() != null)  user.setName(request.getName());
        if (request.getPhone() != null) user.setPhone(request.getPhone());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public AddressResponse addAddress(Long userId, AddressRequest request) {
        User user = findById(userId);
        // If this is the first address, make it default
        boolean isFirst = addressRepository.findByUserId(userId).isEmpty();
        Address address = Address.builder()
                .user(user)
                .label(request.getLabel() != null ? request.getLabel() : "HOME")
                .street(request.getStreet())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .isDefault(isFirst)
                .build();
        return AddressResponse.from(addressRepository.save(address));
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> getAddresses(Long userId) {
        return addressRepository.findByUserId(userId)
                .stream().map(AddressResponse::from).toList();
    }

    private User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + id));
    }
}
