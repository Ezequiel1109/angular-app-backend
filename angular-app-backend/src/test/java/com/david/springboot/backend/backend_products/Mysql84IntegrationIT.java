package com.david.springboot.backend.backend_products;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.sql.SQLException;

import javax.sql.DataSource;

import com.david.springboot.backend.backend_products.entities.Product;
import com.david.springboot.backend.backend_products.repositories.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("mysql-it")
@TestPropertySource(locations = "classpath:application-mysql-it.properties")
@Import(Mysql84TestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class Mysql84IntegrationIT {

    @Autowired
    private MySQLContainer<?> mysql84Container;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void usesOnlyTheDisposableMysql84Container() throws SQLException {
        assertTrue(mysql84Container.isRunning());
        assertTrue(dataSource instanceof DriverManagerDataSource);
        assertTrue(mysql84Container.getMappedPort(3306) != 3306);
        try (var connection = dataSource.getConnection()) {
            assertEquals("MySQL", connection.getMetaData().getDatabaseProductName());
            assertTrue(connection.getMetaData().getDatabaseProductVersion().startsWith("8.4."));
            assertTrue(connection.getMetaData().getURL()
                    .contains(":" + mysql84Container.getMappedPort(3306) + "/"));
            assertEquals(mysql84Container.getDatabaseName(), connection.getCatalog());
        }
    }

    @Test
    @Transactional
    void productEntitySupportsJpaCrudAndGeneratedIds() {
        Product product = new Product();
        product.setName("Integration product");
        product.setPrice(10L);
        product.setQuantity(2L);
        product.setDescription("MySQL 8.4");

        Product saved = productRepository.save(product);
        assertNotNull(saved.getId());
        assertEquals("Integration product", productRepository.findById(saved.getId()).orElseThrow().getName());

        saved.setQuantity(3L);
        productRepository.save(saved);
        assertEquals(3L, productRepository.findById(saved.getId()).orElseThrow().getQuantity());

        productRepository.deleteById(saved.getId());
        assertFalse(productRepository.existsById(saved.getId()));
    }

    @Test
    @Transactional
    void restCrudPreservesIdsAndHalContract() throws Exception {
        String initial = "{\"name\":\"REST product\",\"price\":20,\"quantity\":1,\"description\":\"Created\"}";
        var created = mockMvc.perform(post("/products")
                        .contentType("application/json")
                        .accept("application/hal+json")
                        .content(initial))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();

        String path = URI.create(created.getResponse().getHeader("Location")).getPath();
        Long id = Long.valueOf(path.substring(path.lastIndexOf('/') + 1));
        mockMvc.perform(get(path).accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("REST product"))
                .andExpect(jsonPath("$._links.self.href").exists());

        String updated = "{\"name\":\"Updated product\",\"price\":25,\"quantity\":4,\"description\":\"Updated\"}";
        mockMvc.perform(put(path).contentType("application/json").content(updated))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(path).accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated product"))
                .andExpect(jsonPath("$.quantity").value(4));

        mockMvc.perform(delete(path)).andExpect(status().isNoContent());
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @Test
    void corsAllowsTheFrontendOrigin() throws Exception {
        mockMvc.perform(options("/products")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }
}
