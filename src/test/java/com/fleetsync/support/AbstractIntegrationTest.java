package com.fleetsync.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base de las pruebas de integración: contexto completo de Spring con
 * PostgreSQL y Redis reales en contenedores (perfil {@code test}).
 * Los contenedores se comparten entre clases gracias a la caché de contexto.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {
}
