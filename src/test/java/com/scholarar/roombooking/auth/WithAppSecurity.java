package com.scholarar.roombooking.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.common.config.ClockConfig;
import com.scholarar.roombooking.user.UserRepository;

// Puts our real security rules into a @WebMvcTest; the user lookup is a mock.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({SecurityConfig.class, ClockConfig.class})
@EnableConfigurationProperties({AuthProperties.class, BookingProperties.class})
@TestPropertySource(properties = "auth.jwt-secret=" + TestTokens.SECRET)
@MockitoBean(types = UserRepository.class)
public @interface WithAppSecurity {
}
