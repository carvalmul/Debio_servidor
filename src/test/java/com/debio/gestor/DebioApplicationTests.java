package com.debio.gestor;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.debio.model.Usuario;
import com.debio.model.Persona;
import com.debio.model.Deuda;
import com.debio.repository.UsuarioRepository;
import com.debio.repository.PersonaRepository;
import com.debio.repository.DeudaRepository;
import com.debio.repository.PagoRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DebioApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private DeudaRepository deudaRepository;

    @Autowired
    private PagoRepository pagoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final String EMAIL_A = "usuario.a@example.com";
    private static final String EMAIL_B = "usuario.b@example.com";
    private static final String PASSWORD = "DebioPrueba123!";

    // Sesión HTTP y token CSRF reales, obtenidos de los endpoints.
    // No se desactivan filtros ni se simula la autenticación con @WithMockUser.
    private record SesionPrueba(MockHttpSession sesion, String cabecera,
                                String token) {
    }

    private SesionPrueba sesionActual;

    @BeforeEach
    void prepararUsuarioAutenticado() throws Exception {
        registrarCuenta("Usuario A", EMAIL_A, PASSWORD);
        sesionActual = iniciarSesion(EMAIL_A, PASSWORD);
    }

    private SesionPrueba obtenerCsrf(MockHttpSession sesion) throws Exception {
        MockHttpServletRequestBuilder solicitud = get("/auth/csrf");
        if (sesion != null) {
            solicitud.session(sesion);
        }

        MvcResult resultado = mockMvc.perform(solicitud)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.headerName").isNotEmpty())
                .andReturn();

        String respuesta = resultado.getResponse().getContentAsString();
        MockHttpSession sesionObtenida = (MockHttpSession)
                resultado.getRequest().getSession(false);
        assertNotNull(sesionObtenida);

        String cabecera = JsonPath.read(respuesta, "$.headerName");
        String token = JsonPath.read(respuesta, "$.token");

        return new SesionPrueba(sesionObtenida, cabecera, token);
    }

    private String cuerpoRegistro(String nombre, String email, String password) {
        return """
                {
                    "nombre": "%s",
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(nombre, email, password);
    }

    private void registrarCuenta(String nombre, String email, String password)
            throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);
        peticionComo(anonima, post("/auth/registro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoRegistro(nombre, email, password)))
                .andExpect(status().isCreated());
    }

    private SesionPrueba iniciarSesion(String email, String password)
            throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);

        MvcResult resultado = peticionComo(anonima, post("/auth/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", email)
                .param("password", password))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession autenticada = (MockHttpSession)
                resultado.getRequest().getSession(false);
        assertNotNull(autenticada);

        // Spring Security cambia el token CSRF tras autenticarse.
        return obtenerCsrf(autenticada);
    }

    private ResultActions peticionComo(SesionPrueba sesion,
                                        MockHttpServletRequestBuilder solicitud)
            throws Exception {
        return mockMvc.perform(solicitud.session(sesion.sesion())
                .header(sesion.cabecera(), sesion.token()));
    }

    private ResultActions peticion(MockHttpServletRequestBuilder solicitud)
            throws Exception {
        return peticionComo(sesionActual, solicitud);
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email).orElseThrow();
    }

    private SesionPrueba crearSegundoUsuario() throws Exception {
        registrarCuenta("Usuario B", EMAIL_B, PASSWORD);
        return iniciarSesion(EMAIL_B, PASSWORD);
    }

    private String cuerpoPersona(String nombre) {
        return """
                {"nombre": "%s"}
                """.formatted(nombre);
    }

    private Long idRespuesta(ResultActions resultado) throws Exception {
        String respuesta = resultado.andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.id").exists())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(respuesta, "$.id");
        return id.longValue();
    }

    // ==================================================
    // MÉTODOS AUXILIARES
    // ==================================================

    private Long crearPersona(String nombre) throws Exception {

        String respuesta = peticion(post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "nombre": "%s"
                        }
                        """.formatted(nombre)))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.nombre").value(nombre))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Number id = JsonPath.read(respuesta, "$.id");

        return id.longValue();
    }

    private String cuerpoDeuda(Long deudorId, Long acreedorId,
                               String concepto, String importe) {

        return """
                {
                    "personaDeudoraId": %d,
                    "personaAcreedoraId": %d,
                    "concepto": "%s",
                    "importe": %s
                }
                """.formatted(
                        deudorId,
                        acreedorId,
                        concepto,
                        importe
                );
    }

    private Long crearDeuda(Long deudorId, Long acreedorId,
                            String importe) throws Exception {

        String respuesta = peticion(post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudorId,
                        acreedorId,
                        "Deuda de prueba",
                        importe
                )))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.id").exists())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Number id = JsonPath.read(respuesta, "$.id");

        return id.longValue();
    }

    private Long crearDeuda(String importe) throws Exception {

        Long deudorId = crearPersona("Alejandro");
        Long acreedorId = crearPersona("María");

        return crearDeuda(deudorId, acreedorId, importe);
    }

    private Long registrarPago(Long deudaId, String importe)
            throws Exception {

        String respuesta = peticion(
                post("/deudas/{deudaId}/pagos", deudaId)
                        .param("importe", importe))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.id").exists())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Number id = JsonPath.read(respuesta, "$.id");

        return id.longValue();
    }

    private void comprobarEstadoDeuda(Long deudaId,
                                    String importe,
                                    String totalPagado,
                                    String pendiente,
                                    boolean pagada)
            throws Exception {

        String respuesta = peticion(
                get("/deudas/{id}", deudaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagada").value(pagada))
                .andReturn()
                .getResponse()
                .getContentAsString();

        comprobarDecimal(respuesta, "$.importe", importe);
        comprobarDecimal(respuesta, "$.totalPagado", totalPagado);
        comprobarDecimal(respuesta, "$.importePendiente", pendiente);
    }

    private void comprobarDecimal(String json, String ruta,
                                   String esperado) {

        // Extraemos el número directamente del JSON para evitar
        // que una conversión intermedia a double pierda precisión.

        String campo = ruta.substring(2);

        java.util.regex.Pattern patron =
                java.util.regex.Pattern.compile(
                        "\"" + java.util.regex.Pattern.quote(campo)
                                + "\"\\s*:\\s*"
                                + "(-?\\d+(?:\\.\\d+)?"
                                + "(?:[eE][+-]?\\d+)?)"
                );

        java.util.regex.Matcher resultado = patron.matcher(json);

        org.junit.jupiter.api.Assertions.assertTrue(
                resultado.find(),
                "No se ha encontrado el campo " + campo
        );

        java.math.BigDecimal valorReal =
                new java.math.BigDecimal(resultado.group(1));

        java.math.BigDecimal valorEsperado =
                new java.math.BigDecimal(esperado);

        assertEquals(
                0,
                valorReal.compareTo(valorEsperado),
                "Importe incorrecto en " + campo
        );
    }

    private void comprobarSaldo(String endpoint, Long personaId,
                                 String esperado) throws Exception {

        String respuesta = peticion(
                get(endpoint).param("personaId", personaId.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertEquals(
                0,
                new java.math.BigDecimal(respuesta.trim())
                        .compareTo(new java.math.BigDecimal(esperado))
        );
    }

    // ==================================================
    // 1. ARRANQUE DE LA APLICACIÓN
    // ==================================================

    @Test
    void contextLoads() {
    }

    // ==================================================
    // 2. TESTS DE PERSONAS
    // ==================================================

    @Test
    void crearPersonaCorrectamente() throws Exception {

        crearPersona("Alejandro");
    }

    @Test
    void listarPersonasCorrectamente() throws Exception {

        crearPersona("Alejandro");
        crearPersona("María");

        peticion(get("/personas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void obtenerPersonaPorId() throws Exception {

        Long id = crearPersona("Alejandro");

        peticion(get("/personas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Alejandro"));
    }

    @Test
    void obtenerPersonaInexistente() throws Exception {

        peticion(get("/personas/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound());
    }

    @Test
    void actualizarPersonaCorrectamente() throws Exception {

        Long id = crearPersona("Alejandro");

        peticion(put("/personas/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "nombre": "Alex"
                        }
                        """))
                .andExpect(status().is2xxSuccessful());

        peticion(get("/personas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Alex"));
    }

    @Test
    void eliminarPersonaCorrectamente() throws Exception {

        Long id = crearPersona("Alejandro");

        peticion(delete("/personas/{id}", id))
                .andExpect(status().is2xxSuccessful());

        peticion(get("/personas/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarPersonaConNombreVacio() throws Exception {

        peticion(post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "nombre": ""
                        }
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rechazarPersonaConNombreNulo() throws Exception {

        peticion(post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "nombre": null
                        }
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rechazarEliminacionDePersonaConDeuda() throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        crearDeuda(deudor, acreedor, "100.00");

        peticion(delete("/personas/{id}", deudor))
                .andExpect(status().isConflict());

        peticion(delete("/personas/{id}", acreedor))
                .andExpect(status().isConflict());
    }

    // ==================================================
    // 3. TESTS DE DEUDAS
    // ==================================================

    @Test
    void crearDeudaCorrectamente() throws Exception {

        Long deudaId = crearDeuda("100.35");

        comprobarEstadoDeuda(
                deudaId, "100.35", "0", "100.35", false);
    }

    @Test
    void listarDeudasCorrectamente() throws Exception {

        crearDeuda("100.00");
        crearDeuda("200.00");

        peticion(get("/deudas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void obtenerDeudaInexistente() throws Exception {

        peticion(get("/deudas/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarDeudaConPersonaInexistente() throws Exception {

        Long deudor = crearPersona("Alejandro");

        peticion(post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor,
                        Long.MAX_VALUE,
                        "Prueba",
                        "100.00"
                )))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarDeudaConsigoMismo() throws Exception {

        Long personaId = crearPersona("Alejandro");

        peticion(post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        personaId,
                        personaId,
                        "Prueba",
                        "100.00"
                )))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rechazarDeudaConConceptoVacio() throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        peticion(post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor, acreedor, "", "100.00"
                )))
                .andExpect(status().isBadRequest());
    }

    @Test
    void actualizarDeudaCorrectamente() throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        Long deudaId = crearDeuda(deudor, acreedor, "100.00");

        peticion(put("/deudas/{id}", deudaId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor,
                        acreedor,
                        "Concepto actualizado",
                        "150.50"
                )))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "150.50", "0", "150.50", false);
    }

    @Test
    void eliminarDeudaCorrectamente() throws Exception {

        Long deudaId = crearDeuda("100.00");

        peticion(delete("/deudas/{id}", deudaId))
                .andExpect(status().is2xxSuccessful());

        peticion(get("/deudas/{id}", deudaId))
                .andExpect(status().isNotFound());
    }

    // ==================================================
    // 4. VALIDACIÓN MONETARIA DE DEUDAS
    // ==================================================

    @Test
    void rechazarDeudasConImportesInvalidos() throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        String[] importesInvalidos = {
                "0",
                "-10.00",
                "10.123",
                "0.001",
                "null",
                "100000000000000000.00"
        };

        for (String importe : importesInvalidos) {

            peticion(post("/deudas")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpoDeuda(
                            deudor,
                            acreedor,
                            "Prueba",
                            importe
                    )))
                    .andExpect(status().isBadRequest());
        }

        peticion(get("/deudas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aceptarImporteMinimoDeUnCentimo() throws Exception {

        Long deudaId = crearDeuda("0.01");

        comprobarEstadoDeuda(
                deudaId, "0.01", "0", "0.01", false);
    }

    @Test
    void aceptarImporteMaximoPermitido() throws Exception {

        String maximo = "99999999999999999.99";

        Long deudaId = crearDeuda(maximo);

        String respuesta = peticion(
                get("/deudas/{id}", deudaId))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        comprobarDecimal(respuesta, "$.importe", maximo);
        comprobarDecimal(respuesta, "$.importePendiente", maximo);
    }

    // ==================================================
    // 5. TESTS DE PAGOS
    // ==================================================

    @Test
    void registrarPagoParcial() throws Exception {

        Long deudaId = crearDeuda("100.35");

        registrarPago(deudaId, "30.15");

        comprobarEstadoDeuda(
                deudaId, "100.35", "30.15", "70.20", false);
    }

    @Test
    void listarPagosDeUnaDeuda() throws Exception {

        Long deudaId = crearDeuda("100.00");

        registrarPago(deudaId, "20.00");
        registrarPago(deudaId, "30.00");

        peticion(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void registrarPagoEnDeudaInexistente() throws Exception {

        peticion(
                post("/deudas/{deudaId}/pagos", Long.MAX_VALUE)
                        .param("importe", "10.00"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarPagoSuperiorAlPendiente() throws Exception {

        Long deudaId = crearDeuda("0.30");

        registrarPago(deudaId, "0.10");

        peticion(
                post("/deudas/{deudaId}/pagos", deudaId)
                        .param("importe", "0.21"))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deudaId, "0.30", "0.10", "0.20", false);

        peticion(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void rechazarPagosConImportesInvalidos() throws Exception {

        Long deudaId = crearDeuda("100.00");

        String[] importesInvalidos = {
                "0",
                "-10.00",
                "10.123",
                "0.001",
                "abc",
                "100000000000000000.00"
        };

        for (String importe : importesInvalidos) {

            peticion(
                    post("/deudas/{deudaId}/pagos", deudaId)
                            .param("importe", importe))
                    .andExpect(status().isBadRequest());
        }

        comprobarEstadoDeuda(
                deudaId, "100.00", "0", "100.00", false);

        peticion(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rechazarPagoSinImporte() throws Exception {

        Long deudaId = crearDeuda("100.00");

        peticion(
                post("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isBadRequest());
    }

    @Test
    void actualizarPagoCorrectamente() throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "30.00");

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "45.50"))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "100.00", "45.50", "54.50", false);
    }

    @Test
    void rechazarActualizacionDePagoExcesivo() throws Exception {

        Long deudaId = crearDeuda("100.00");

        registrarPago(deudaId, "30.00");

        Long pagoId = registrarPago(deudaId, "40.00");

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "70.01"))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deudaId, "100.00", "70.00", "30.00", false);
    }

    @Test
    void rechazarActualizacionDePagoConTresDecimales()
            throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "30.00");

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "20.123"))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deudaId, "100.00", "30.00", "70.00", false);
    }

    @Test
    void eliminarPagoCorrectamente() throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "30.00");

        peticion(
                delete("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "100.00", "0", "100.00", false);
    }

    @Test
    void rechazarModificacionDePagoDeOtraDeuda() throws Exception {

        Long deuda1 = crearDeuda("100.00");
        Long deuda2 = crearDeuda("200.00");

        Long pagoId = registrarPago(deuda1, "30.00");

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deuda2, pagoId)
                        .param("importe", "50.00"))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deuda1, "100.00", "30.00", "70.00", false);

        comprobarEstadoDeuda(
                deuda2, "200.00", "0", "200.00", false);
    }

    @Test
    void rechazarEliminacionDePagoDeOtraDeuda() throws Exception {

        Long deuda1 = crearDeuda("100.00");
        Long deuda2 = crearDeuda("200.00");

        Long pagoId = registrarPago(deuda1, "30.00");

        peticion(
                delete("/deudas/{deudaId}/pagos/{pagoId}",
                        deuda2, pagoId))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deuda1, "100.00", "30.00", "70.00", false);
    }

    // ==================================================
    // 6. PRECISIÓN BIGDECIMAL Y ESTADO DE LAS DEUDAS
    // ==================================================

    @Test
    void comprobarPrecisionBigDecimal() throws Exception {

        Long deudaId = crearDeuda("0.30");

        registrarPago(deudaId, "0.10");

        comprobarEstadoDeuda(
                deudaId, "0.30", "0.10", "0.20", false);

        registrarPago(deudaId, "0.20");

        comprobarEstadoDeuda(
                deudaId, "0.30", "0.30", "0.00", true);
    }

    @Test
    void liquidarDeudaConUnSoloPago() throws Exception {

        Long deudaId = crearDeuda("100.35");

        registrarPago(deudaId, "100.35");

        comprobarEstadoDeuda(
                deudaId, "100.35", "100.35", "0.00", true);
    }

    @Test
    void rechazarPagoEnDeudaYaPagada() throws Exception {

        Long deudaId = crearDeuda("100.00");

        registrarPago(deudaId, "100.00");

        peticion(
                post("/deudas/{deudaId}/pagos", deudaId)
                        .param("importe", "0.01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reabrirDeudaAlModificarPago() throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "100.00");

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "80.00"))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "100.00", "80.00", "20.00", false);
    }

    @Test
    void reabrirDeudaAlEliminarPago() throws Exception {

        Long deudaId = crearDeuda("100.00");

        registrarPago(deudaId, "30.00");

        Long pagoId = registrarPago(deudaId, "70.00");

        comprobarEstadoDeuda(
                deudaId, "100.00", "100.00", "0", true);

        peticion(
                delete("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "100.00", "30.00", "70.00", false);
    }

    @Test
    void rechazarReduccionDeDeudaPorDebajoDeLoPagado()
            throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        Long deudaId = crearDeuda(deudor, acreedor, "100.00");

        registrarPago(deudaId, "60.00");

        peticion(put("/deudas/{id}", deudaId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor,
                        acreedor,
                        "Prueba",
                        "59.99"
                )))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deudaId, "100.00", "60.00", "40.00", false);
    }

    @Test
    void liquidarDeudaAlReducirImporteAlTotalPagado()
            throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        Long deudaId = crearDeuda(deudor, acreedor, "100.00");

        registrarPago(deudaId, "60.00");

        peticion(put("/deudas/{id}", deudaId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor,
                        acreedor,
                        "Prueba",
                        "60.00"
                )))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "60.00", "60.00", "0.00", true);
    }

    @Test
    void reabrirDeudaAlAumentarImporte() throws Exception {

        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        Long deudaId = crearDeuda(deudor, acreedor, "100.00");

        registrarPago(deudaId, "100.00");

        peticion(put("/deudas/{id}", deudaId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(
                        deudor,
                        acreedor,
                        "Prueba",
                        "120.00"
                )))
                .andExpect(status().is2xxSuccessful());

        comprobarEstadoDeuda(
                deudaId, "120.00", "100.00", "20.00", false);
    }

    // ==================================================
    // 7. TESTS DE SALDOS
    // ==================================================

    @Test
    void calcularSaldosCorrectamente() throws Exception {

        Long alejandro = crearPersona("Alejandro");
        Long maria = crearPersona("María");

        Long deuda1 = crearDeuda(
                alejandro, maria, "100.35");

        registrarPago(deuda1, "30.15");

        crearDeuda(maria, alejandro, "20.10");

        comprobarSaldo(
                "/deudas/total-que-debo",
                alejandro, "70.20");

        comprobarSaldo(
                "/deudas/total-que-me-deben",
                alejandro, "20.10");

        comprobarSaldo(
                "/deudas/saldo-neto",
                alejandro, "-50.10");

        comprobarSaldo(
                "/deudas/saldo-neto",
                maria, "50.10");
    }

    @Test
    void excluirDeudasPagadasDeLosSaldos() throws Exception {

        Long alejandro = crearPersona("Alejandro");
        Long maria = crearPersona("María");

        Long deudaId = crearDeuda(
                alejandro, maria, "100.00");

        registrarPago(deudaId, "100.00");

        comprobarSaldo(
                "/deudas/total-que-debo",
                alejandro, "0");

        comprobarSaldo(
                "/deudas/total-que-me-deben",
                maria, "0");

        comprobarSaldo(
                "/deudas/saldo-neto",
                alejandro, "0");
    }

    @Test
    void calcularSaldoDePersonaSinDeudas() throws Exception {

        Long personaId = crearPersona("Alejandro");

        comprobarSaldo(
                "/deudas/total-que-debo",
                personaId, "0");

        comprobarSaldo(
                "/deudas/total-que-me-deben",
                personaId, "0");

        comprobarSaldo(
                "/deudas/saldo-neto",
                personaId, "0");
    }

    @Test
    void rechazarSaldoDePersonaInexistente() throws Exception {

        peticion(get("/deudas/saldo-neto")
                .param("personaId", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isNotFound());
    }

    // ==================================================
    // 8. INTEGRIDAD DE LOS DATOS
    // ==================================================

    @Test
    void eliminarDeudaConPagosAsociados() throws Exception {

        Long deudaId = crearDeuda("100.00");

        registrarPago(deudaId, "20.00");

        Long pagoId = registrarPago(deudaId, "30.00");

        peticion(delete("/deudas/{id}", deudaId))
                .andExpect(status().is2xxSuccessful());

        peticion(get("/deudas/{id}", deudaId))
                .andExpect(status().isNotFound());

        peticion(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isNotFound());

        peticion(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "10.00"))
                .andExpect(status().isNotFound());

        assertFalse(deudaRepository.existsById(deudaId));
        assertFalse(pagoRepository.existsById(pagoId));
        assertTrue(pagoRepository.findByDeudaId(deudaId).isEmpty());
    }

    // ==================================================
    // 9. REGISTRO Y AUTENTICACIÓN
    // ==================================================

    @Test
    void registrarUsuarioConPersonaPropiaYPasswordProtegida() throws Exception {
        registrarCuenta("  Usuario B  ", "USUARIO.B@EXAMPLE.COM", PASSWORD);

        Usuario cuenta = usuario(EMAIL_B);
        assertEquals("Usuario B", cuenta.getNombre());
        assertEquals(EMAIL_B, cuenta.getEmail());
        assertNotEquals(PASSWORD, cuenta.getPassword());
        assertTrue(passwordEncoder.matches(PASSWORD, cuenta.getPassword()));
        assertNotNull(cuenta.getPersonaPropiaId());

        Persona propia = personaRepository.findByIdAndUsuarioId(
                cuenta.getPersonaPropiaId(), cuenta.getId()).orElseThrow();
        assertEquals("Usuario B", propia.getNombre());
        assertEquals(cuenta.getId(), propia.getUsuarioId());
        assertEquals(1, personaRepository.findAllByUsuarioId(cuenta.getId()).size());

        SesionPrueba segunda = iniciarSesion(EMAIL_B, PASSWORD);
        peticionComo(segunda, get("/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(cuenta.getId().intValue()))
                .andExpect(jsonPath("$.nombre").value("Usuario B"))
                .andExpect(jsonPath("$.email").value(EMAIL_B))
                .andExpect(jsonPath("$.personaPropiaId")
                        .value(propia.getId().intValue()))
                .andExpect(jsonPath("$.password").doesNotHaveJsonPath());
    }

    @Test
    void rechazarEmailDuplicadoInclusoConMayusculas() throws Exception {
        long usuariosAntes = usuarioRepository.count();
        long personasAntes = personaRepository.count();
        SesionPrueba anonima = obtenerCsrf(null);

        peticionComo(anonima, post("/auth/registro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoRegistro("Duplicado", "USUARIO.A@EXAMPLE.COM", PASSWORD)))
                .andExpect(status().isConflict());

        assertEquals(usuariosAntes, usuarioRepository.count());
        assertEquals(personasAntes, personaRepository.count());
    }

    @Test
    void rechazarRegistrosConDatosInvalidos() throws Exception {
        long usuariosAntes = usuarioRepository.count();
        long personasAntes = personaRepository.count();
        SesionPrueba anonima = obtenerCsrf(null);
        String[] cuerpos = {
                cuerpoRegistro("", EMAIL_B, PASSWORD),
                cuerpoRegistro("   ", EMAIL_B, PASSWORD),
                cuerpoRegistro("B", "correo-invalido", PASSWORD),
                cuerpoRegistro("B", "", PASSWORD),
                cuerpoRegistro("B", EMAIL_B, "1234567"),
                cuerpoRegistro("B", EMAIL_B, "a".repeat(73)),
                cuerpoRegistro("B", EMAIL_B, "á".repeat(37)),
                cuerpoRegistro("a".repeat(101), EMAIL_B, PASSWORD),
                "{}"
        };

        for (String cuerpo : cuerpos) {
            peticionComo(anonima, post("/auth/registro")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo))
                    .andExpect(status().isBadRequest());
        }

        assertEquals(usuariosAntes, usuarioRepository.count());
        assertEquals(personasAntes, personaRepository.count());
    }

    @Test
    void iniciarSesionCorrectamenteYMantenerLaSesion() throws Exception {
        SesionPrueba autenticada = iniciarSesion("USUARIO.A@EXAMPLE.COM", PASSWORD);
        Usuario cuenta = usuario(EMAIL_A);

        peticionComo(autenticada, get("/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_A))
                .andExpect(jsonPath("$.personaPropiaId")
                        .value(cuenta.getPersonaPropiaId().intValue()));

        // No se vuelve a enviar la contraseña ni el email.
        mockMvc.perform(get("/personas").session(autenticada.sesion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/auth/me").session(autenticada.sesion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_A));
    }

    @Test
    void rechazarLoginConPasswordIncorrecta() throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);
        peticionComo(anonima, post("/auth/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", EMAIL_A)
                .param("password", "Incorrecta123"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/auth/me").session(anonima.sesion()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rechazarLoginConEmailInexistente() throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);
        peticionComo(anonima, post("/auth/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", "inexistente@example.com")
                .param("password", PASSWORD))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/auth/me").session(anonima.sesion()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cerrarSesionEInvalidarSesionHttp() throws Exception {
        MockHttpSession sesion = sesionActual.sesion();

        peticion(get("/auth/me")).andExpect(status().isOk());
        peticion(post("/auth/logout")).andExpect(status().isOk());

        assertTrue(sesion.isInvalid());
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/personas"))
                .andExpect(status().isUnauthorized());
    }

    // ==================================================
    // 10. PETICIONES ANÓNIMAS Y PROTECCIÓN CSRF
    // ==================================================

    @Test
    void rechazarConsultasSinAutenticacion() throws Exception {
        String[] rutas = {"/auth/me", "/personas", "/personas/1",
                "/deudas", "/deudas/1", "/deudas/1/pagos",
                "/deudas/total-que-debo?personaId=1",
                "/deudas/total-que-me-deben?personaId=1",
                "/deudas/saldo-neto?personaId=1"};

        for (String ruta : rutas) {
            mockMvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void rechazarEscriturasAnonimasInclusoConCsrfValido() throws Exception {
        Long personaId = crearPersona("Contacto");
        Long deudaId = crearDeuda("100.00");
        Long pagoId = registrarPago(deudaId, "20.00");
        SesionPrueba anonima = obtenerCsrf(null);

        for (MockHttpServletRequestBuilder solicitud : new MockHttpServletRequestBuilder[]{
                post("/personas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPersona("Intruso")),
                put("/personas/{id}", personaId).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPersona("Intruso")),
                delete("/personas/{id}", personaId),
                post("/deudas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeuda(personaId, usuario(EMAIL_A).getPersonaPropiaId(), "Intruso", "10")),
                put("/deudas/{id}", deudaId).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeuda(personaId, usuario(EMAIL_A).getPersonaPropiaId(), "Intruso", "10")),
                delete("/deudas/{id}", deudaId),
                post("/deudas/{id}/pagos", deudaId).param("importe", "10"),
                put("/deudas/{id}/pagos/{pagoId}", deudaId, pagoId).param("importe", "10"),
                delete("/deudas/{id}/pagos/{pagoId}", deudaId, pagoId)}) {
            peticionComo(anonima, solicitud).andExpect(status().isUnauthorized());
        }

        peticion(get("/personas/{id}", personaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Contacto"));
        comprobarEstadoDeuda(deudaId, "100", "20", "80", false);
    }

    @Test
    void rechazarRegistroYLoginSinCsrf() throws Exception {
        mockMvc.perform(post("/auth/registro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoRegistro("B", EMAIL_B, PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", EMAIL_A)
                .param("password", PASSWORD))
                .andExpect(status().isForbidden());
        assertFalse(usuarioRepository.existsByEmail(EMAIL_B));
    }

    @Test
    void rechazarEscriturasAutenticadasSinCsrf() throws Exception {
        Long personaId = crearPersona("Contacto");
        Long deudaId = crearDeuda("100.00");
        Long pagoId = registrarPago(deudaId, "20.00");
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        long personasAntes = personaRepository.count();
        long deudasAntes = deudaRepository.count();
        long pagosAntes = pagoRepository.count();

        for (MockHttpServletRequestBuilder solicitud : new MockHttpServletRequestBuilder[]{
                post("/personas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPersona("Sin token")),
                put("/personas/{id}", personaId).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPersona("Sin token")),
                delete("/personas/{id}", personaId),
                post("/deudas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeuda(propia, personaId, "Sin token", "100")),
                put("/deudas/{id}", deudaId).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDeuda(propia, personaId, "Sin token", "100")),
                delete("/deudas/{id}", deudaId),
                post("/deudas/{id}/pagos", deudaId).param("importe", "10"),
                put("/deudas/{id}/pagos/{pagoId}", deudaId, pagoId).param("importe", "10"),
                delete("/deudas/{id}/pagos/{pagoId}", deudaId, pagoId),
                post("/auth/logout")}) {
            mockMvc.perform(solicitud.session(sesionActual.sesion()))
                    .andExpect(status().isForbidden());
        }

        assertEquals(personasAntes, personaRepository.count());
        assertEquals(deudasAntes, deudaRepository.count());
        assertEquals(pagosAntes, pagoRepository.count());
        peticion(get("/personas/{id}", personaId))
                .andExpect(jsonPath("$.nombre").value("Contacto"));
        comprobarEstadoDeuda(deudaId, "100", "20", "80", false);
        peticion(get("/auth/me")).andExpect(status().isOk());
    }

    @Test
    void rechazarCsrfIncorrecto() throws Exception {
        long personasAntes = personaRepository.count();
        mockMvc.perform(post("/personas")
                .session(sesionActual.sesion())
                .header(sesionActual.cabecera(), "token-incorrecto")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Intruso")))
                .andExpect(status().isForbidden());
        assertEquals(personasAntes, personaRepository.count());
    }

    @Test
    void rechazarTokenCsrfAnteriorAlLogin() throws Exception {
        SesionPrueba antes = obtenerCsrf(null);
        MvcResult login = peticionComo(antes, post("/auth/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", EMAIL_A)
                .param("password", PASSWORD))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession autenticada = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(autenticada);
        SesionPrueba despues = obtenerCsrf(autenticada);
        mockMvc.perform(post("/personas").session(autenticada)
                .header(antes.cabecera(), antes.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Token anterior")))
                .andExpect(status().isForbidden());

        peticionComo(despues, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Token nuevo")))
                .andExpect(status().isCreated());
    }

    // ==================================================
    // 11. AISLAMIENTO DE PERSONAS Y PROPIEDAD
    // ==================================================

    @Test
    void asignarPropietarioDePersonaDesdeLaSesion() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long personaA = crearPersona("Contacto A");
        Long personaB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));

        assertEquals(usuario(EMAIL_A).getId(), personaRepository.findById(personaA)
                .orElseThrow().getUsuarioId());
        assertEquals(usuario(EMAIL_B).getId(), personaRepository.findById(personaB)
                .orElseThrow().getUsuarioId());
    }

    @Test
    void listarUnicamenteLasPersonasDelUsuarioConectado() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        Long contactoA = crearPersona("Contacto A");
        Long contactoB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));

        String listaA = peticion(get("/personas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        String listaB = peticionComo(segunda, get("/personas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();

        assertEquals(java.util.Set.of(propiaA, contactoA), idsDeLista(listaA));
        assertEquals(java.util.Set.of(propiaB, contactoB), idsDeLista(listaB));
    }

    private java.util.Set<Long> idsDeLista(String json) {
        java.util.List<Number> ids = JsonPath.read(json, "$[*].id");
        java.util.Set<Long> resultado = new java.util.HashSet<>();
        for (Number id : ids) {
            resultado.add(id.longValue());
        }
        return resultado;
    }

    @Test
    void rechazarConsultaModificacionYEliminacionDePersonaAjena() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long contacto = crearPersona("Privado A");

        peticionComo(segunda, get("/personas/{id}", contacto))
                .andExpect(status().isNotFound());
        peticionComo(segunda, put("/personas/{id}", contacto)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Modificado por B")))
                .andExpect(status().isNotFound());
        peticionComo(segunda, delete("/personas/{id}", contacto))
                .andExpect(status().isNotFound());

        peticion(get("/personas/{id}", contacto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Privado A"));
    }

    @Test
    void impedirEliminarLaPersonaPropia() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        peticion(delete("/personas/{id}", propia))
                .andExpect(status().isConflict());
        peticion(get("/personas/{id}", propia)).andExpect(status().isOk());
        assertEquals(propia, usuario(EMAIL_A).getPersonaPropiaId());
    }

    // ==================================================
    // 12. AISLAMIENTO DE DEUDAS Y SALDOS
    // ==================================================

    @Test
    void listarUnicamenteLasDeudasDelUsuarioConectado() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long deudaA = crearDeuda("100.00");
        Long contactoB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));
        Long deudaB = idRespuesta(peticionComo(segunda, post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(usuario(EMAIL_B).getPersonaPropiaId(),
                        contactoB, "Deuda B", "200.00"))));

        assertEquals(usuario(EMAIL_A).getId(), deudaRepository.findById(deudaA)
                .orElseThrow().getUsuarioId());
        assertEquals(usuario(EMAIL_B).getId(), deudaRepository.findById(deudaB)
                .orElseThrow().getUsuarioId());

        String listaA = peticion(get("/deudas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        String listaB = peticionComo(segunda, get("/deudas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(java.util.Set.of(deudaA), idsDeLista(listaA));
        assertEquals(java.util.Set.of(deudaB), idsDeLista(listaB));
    }

    @Test
    void rechazarCrearDeudasConPersonasAjenas() throws Exception {
        crearSegundoUsuario();
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        long deudasAntes = deudaRepository.count();

        for (String cuerpo : new String[]{
                cuerpoDeuda(propiaA, propiaB, "Acreedor ajeno", "100"),
                cuerpoDeuda(propiaB, propiaA, "Deudor ajeno", "100")}) {
            peticion(post("/deudas").contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo)).andExpect(status().isNotFound());
        }
        assertEquals(deudasAntes, deudaRepository.count());
    }

    @Test
    void rechazarModificarDeudaPropiaConPersonasAjenas() throws Exception {
        crearSegundoUsuario();
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long contactoA = crearPersona("Contacto A");
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        Long deuda = crearDeuda(propiaA, contactoA, "100.00");

        for (String cuerpo : new String[]{
                cuerpoDeuda(propiaA, propiaB, "Acreedor ajeno", "200"),
                cuerpoDeuda(propiaB, contactoA, "Deudor ajeno", "200")}) {
            peticion(put("/deudas/{id}", deuda).contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo)).andExpect(status().isNotFound());
        }

        peticion(get("/deudas/{id}", deuda))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaDeudoraId").value(propiaA.intValue()))
                .andExpect(jsonPath("$.personaAcreedoraId").value(contactoA.intValue()));
        comprobarEstadoDeuda(deuda, "100", "0", "100", false);
    }

    @Test
    void rechazarConsultaModificacionYEliminacionDeDeudaAjena() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long deuda = crearDeuda("100.00");
        Long pago = registrarPago(deuda, "20.00");
        Long contactoB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();

        peticionComo(segunda, get("/deudas/{id}", deuda))
                .andExpect(status().isNotFound());
        peticionComo(segunda, put("/deudas/{id}", deuda)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(propiaB, contactoB, "Intruso", "500")))
                .andExpect(status().isNotFound());
        peticionComo(segunda, delete("/deudas/{id}", deuda))
                .andExpect(status().isNotFound());

        comprobarEstadoDeuda(deuda, "100", "20", "80", false);
        assertTrue(pagoRepository.existsById(pago));
    }

    @Test
    void rechazarConsultaDeSaldosDePersonasAjenas() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long contactoA = crearPersona("Contacto A");
        Long deuda = crearDeuda(propiaA, contactoA, "100");
        registrarPago(deuda, "20");

        for (String endpoint : new String[]{"/deudas/total-que-debo",
                "/deudas/total-que-me-deben", "/deudas/saldo-neto"}) {
            peticionComo(segunda, get(endpoint).param("personaId", propiaA.toString()))
                    .andExpect(status().isNotFound());
            peticionComo(segunda, get(endpoint).param("personaId", contactoA.toString()))
                    .andExpect(status().isNotFound());
        }

        comprobarSaldo("/deudas/total-que-debo", propiaA, "80");
        comprobarSaldo("/deudas/saldo-neto", propiaA, "-80");
    }

    @Test
    void calcularSaldoDeLaPersonaPropiaSinMezclarUsuarios() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        Long contactoA = crearPersona("Contacto A");
        Long deudaA = crearDeuda(propiaA, contactoA, "100");
        registrarPago(deudaA, "30");
        crearDeuda(contactoA, propiaA, "20");

        Long contactoB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));
        idRespuesta(peticionComo(segunda, post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(contactoB, propiaB, "Deuda B", "500"))));

        comprobarSaldo("/deudas/total-que-debo", propiaA, "70");
        comprobarSaldo("/deudas/total-que-me-deben", propiaA, "20");
        comprobarSaldo("/deudas/saldo-neto", propiaA, "-50");
        String saldoB = peticionComo(segunda, get("/deudas/saldo-neto")
                .param("personaId", propiaB.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(0, new java.math.BigDecimal(saldoB.trim())
                .compareTo(new java.math.BigDecimal("500")));
    }

    // ==================================================
    // 13. AISLAMIENTO DE PAGOS
    // ==================================================

    @Test
    void rechazarTodasLasOperacionesSobrePagosDeDeudaAjena() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long deuda = crearDeuda("100");
        Long pago = registrarPago(deuda, "20");

        peticionComo(segunda, get("/deudas/{id}/pagos", deuda))
                .andExpect(status().isNotFound());
        peticionComo(segunda, post("/deudas/{id}/pagos", deuda).param("importe", "10"))
                .andExpect(status().isNotFound());
        peticionComo(segunda, put("/deudas/{id}/pagos/{pagoId}", deuda, pago)
                .param("importe", "50"))
                .andExpect(status().isNotFound());
        peticionComo(segunda, delete("/deudas/{id}/pagos/{pagoId}", deuda, pago))
                .andExpect(status().isNotFound());

        comprobarEstadoDeuda(deuda, "100", "20", "80", false);
        peticion(get("/deudas/{id}/pagos", deuda))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(pago.intValue()));
    }

    @Test
    void rechazarPagoAjenoAunqueSeIndiqueUnaDeudaPropia() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long deudaA = crearDeuda("100");
        Long pagoA = registrarPago(deudaA, "20");
        Long contactoB = idRespuesta(peticionComo(segunda, post("/personas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoPersona("Contacto B"))));
        Long deudaB = idRespuesta(peticionComo(segunda, post("/deudas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(usuario(EMAIL_B).getPersonaPropiaId(),
                        contactoB, "Deuda B", "200"))));
        Long pagoB = idRespuesta(peticionComo(segunda, post("/deudas/{id}/pagos", deudaB)
                .param("importe", "30")));

        // B intenta acceder a un pago de A a través de una deuda de B.
        peticionComo(segunda, put("/deudas/{id}/pagos/{pagoId}", deudaB, pagoA)
                .param("importe", "50"))
                .andExpect(status().isNotFound());
        peticionComo(segunda, delete("/deudas/{id}/pagos/{pagoId}", deudaB, pagoA))
                .andExpect(status().isNotFound());
        // También comprobamos la dirección inversa.
        peticion(put("/deudas/{id}/pagos/{pagoId}", deudaA, pagoB).param("importe", "50"))
                .andExpect(status().isNotFound());
        peticion(delete("/deudas/{id}/pagos/{pagoId}", deudaA, pagoB))
                .andExpect(status().isNotFound());

        comprobarEstadoDeuda(deudaA, "100", "20", "80", false);
        String respuestaB = peticionComo(segunda, get("/deudas/{id}", deudaB))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        comprobarDecimal(respuestaB, "$.totalPagado", "30");
        comprobarDecimal(respuestaB, "$.importePendiente", "170");
        assertTrue(pagoRepository.existsById(pagoA));
        assertTrue(pagoRepository.existsById(pagoB));
    }

    // ==================================================
    // 14. REGISTROS ANTERIORES A LA AUTENTICACIÓN
    // ==================================================

    @Test
    void ocultarRegistrosAntiguosSinPropietario() throws Exception {
        Persona antigua1 = personaRepository.save(new Persona("Antigua 1"));
        Persona antigua2 = personaRepository.save(new Persona("Antigua 2"));
        Deuda antigua = deudaRepository.save(new Deuda(antigua1.getId(),
                antigua2.getId(), "Deuda antigua", new java.math.BigDecimal("100.00")));

        peticion(get("/personas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        peticion(get("/personas/{id}", antigua1.getId()))
                .andExpect(status().isNotFound());
        peticion(get("/deudas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        peticion(get("/deudas/{id}", antigua.getId())).andExpect(status().isNotFound());
        peticion(get("/deudas/{id}/pagos", antigua.getId())).andExpect(status().isNotFound());
        peticion(delete("/deudas/{id}", antigua.getId())).andExpect(status().isNotFound());
        assertTrue(deudaRepository.existsById(antigua.getId()));
    }
}
