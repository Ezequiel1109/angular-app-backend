package com.david.springboot.backend.backend_products;

import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
@Profile("mysql-it")
class Mysql84TestConfiguration {

    @Bean(initMethod = "start", destroyMethod = "close")
    @SuppressWarnings("resource")
    MySQLContainer mysql84Container() {
        MySQLContainer container = new MySQLContainer(DockerImageName.parse("mysql:8.4.13.1"))
                .withDatabaseName("db_backend_it")
                .withUsername("mysql_it_user")
                .withPassword(UUID.randomUUID().toString());
        return container;
    }

    @Bean
    @Primary
    DataSource mysql84DataSource(MySQLContainer mysql84Container) {
        if (!mysql84Container.isRunning() || mysql84Container.getMappedPort(3306) == 3306) {
            throw new IllegalStateException("An isolated MySQL container is required");
        }

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
        dataSource.setUrl(mysql84Container.getJdbcUrl());
        dataSource.setUsername(mysql84Container.getUsername());
        dataSource.setPassword(mysql84Container.getPassword());
        return dataSource;
    }
}
