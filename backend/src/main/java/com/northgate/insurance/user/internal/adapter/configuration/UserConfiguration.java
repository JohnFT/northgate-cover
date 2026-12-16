package com.northgate.insurance.user.internal.adapter.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserJpaRepository;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.internal.adapter.out.persistence.mappers.UserMapper;
import com.northgate.insurance.user.internal.adapter.out.persistence.repositories.UserRepositoryAdapter;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.application.services.UserService;

@Configuration(proxyBeanMethods = false)
public class UserConfiguration {

    @Bean
    UserMapper userMapper() {
        return new UserMapper();
    }

    @Bean
    UserRepositoryInterface userRepository(
            UserJpaRepository repository,
            UserMapper mapper) {

        return new UserRepositoryAdapter(
                repository,
                mapper);
    }

    @Bean
    UserServiceInterface userService(
            UserRepositoryInterface repository) {

        return new UserService(repository);
    }

}
