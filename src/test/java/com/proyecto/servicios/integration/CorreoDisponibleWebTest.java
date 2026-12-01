package com.proyecto.servicios.integration;

import com.proyecto.servicios.config.SecurityConfig;
import com.proyecto.servicios.controller.ClienteController;
import com.proyecto.servicios.exception.ApiErrorResponseWriter;
import com.proyecto.servicios.exception.GlobalExceptionHandler;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.security.JwtAuthenticationFilter;
import com.proyecto.servicios.security.JwtTokenProvider;
import com.proyecto.servicios.security.SesionService;
import com.proyecto.servicios.service.ClienteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Consulta de correo antes del registro, por la cadena de seguridad real: pública y con validación. */
@WebMvcTest
@ContextConfiguration(classes = {
        ClienteController.class, SecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class,
        SesionService.class, ApiErrorResponseWriter.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.jwt.secret=clave-de-pruebas-con-mas-de-32-caracteres-123456")
class CorreoDisponibleWebTest {

    @Autowired private MockMvc mvc;

    @MockBean private ClienteService clientes;
    @MockBean private UsuarioRepository usuarioRepository;
    @MockBean private StringRedisTemplate redis;

    @Test
    void esPublicaYAvisaCuandoElCorreoYaTieneCuenta() throws Exception {
        when(clientes.correoDisponible("ana@example.com")).thenReturn(false);

        mvc.perform(post("/clientes/correo-disponible").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos.disponible").value(false))
                .andExpect(jsonPath("$.mensaje").value("Este correo ya tiene una cuenta"));
    }

    @Test
    void unCorreoMalEscritoResponde400SinConsultar() throws Exception {
        mvc.perform(post("/clientes/correo-disponible").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana\"}"))
                .andExpect(status().isBadRequest());
        verify(clientes, never()).correoDisponible(anyString());
    }
}
