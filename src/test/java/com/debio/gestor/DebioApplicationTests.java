package com.debio.gestor;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import com.debio.service.CorreoService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.anyString;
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

    @MockitoBean
    private CorreoService correoService;

    private final Map<String, String> codigos = new HashMap<>();

    @BeforeEach
    void prepararUsuarioAutenticado() throws Exception {
        codigos.clear();
        doAnswer(invocacion -> {
            String email = invocacion.getArgument(0);
            String finalidad = invocacion.getArgument(1);
            String codigo = invocacion.getArgument(2);
            codigos.put(email + "|" + finalidad, codigo);
            return null;
        }).when(correoService).enviarCodigo(anyString(), anyString(), anyString());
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
        String normalizado = email.trim().toLowerCase(Locale.ROOT);
        String codigo = codigos.get(normalizado + "|verificar tu cuenta");
        assertNotNull(codigo);
        peticionComo(anonima, post("/auth/verificar").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","codigo":"%s"}
                        """.formatted(normalizado, codigo)))
                .andExpect(status().isNoContent());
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
        Long acreedorId = usuario(EMAIL_A).getPersonaPropiaId();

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

        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deudor = crearPersona("Alejandro");
        Long acreedor = crearPersona("María");

        crearDeuda(deudor, propia, "100.00");
        crearDeuda(propia, acreedor, "50.00");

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

        Long deudor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long acreedor = usuario(EMAIL_A).getPersonaPropiaId();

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
        Long maria = usuario(EMAIL_A).getPersonaPropiaId();

        Long deuda1 = crearDeuda(
                alejandro, maria, "100.35");

        registrarPago(deuda1, "30.15");

        crearDeuda(maria, alejandro, "20.10");

        comprobarSaldo(
                "/deudas/total-que-debo",
                alejandro, "50.10");

        comprobarSaldo(
                "/deudas/total-que-me-deben",
                alejandro, "0");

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
        Long maria = usuario(EMAIL_A).getPersonaPropiaId();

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

        comprobarSaldo("/deudas/total-que-debo", propiaA, "50");
        comprobarSaldo("/deudas/total-que-me-deben", propiaA, "0");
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

    // ==================================================
    // 15. AJUSTES DE CUENTA, REPARTO Y VINCULACIONES
    // ==================================================

    @Test
    void editarPerfilEInvalidarSesionesAnteriores() throws Exception {
        SesionPrueba otraSesion = iniciarSesion(EMAIL_A, PASSWORD);
        Long personaId = usuario(EMAIL_A).getPersonaPropiaId();
        String nuevoEmail = "nuevo@example.com";
        peticion(post("/cuenta/correo/codigo").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Nuevo nombre","email":"%s","passwordActual":"%s"}
                        """.formatted(nuevoEmail, PASSWORD)))
                .andExpect(status().isNoContent());
        String codigo = codigos.get(nuevoEmail + "|cambiar tu correo");
        assertNotNull(codigo);
        peticion(put("/cuenta/perfil").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Nuevo nombre","email":"%s","passwordActual":"%s","codigo":"%s"}
                        """.formatted(nuevoEmail, PASSWORD, codigo)))
                .andExpect(status().isNoContent());
        peticionComo(otraSesion, get("/auth/me")).andExpect(status().isUnauthorized());
        SesionPrueba nueva = iniciarSesion(nuevoEmail, PASSWORD);
        peticionComo(nueva, get("/auth/me"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nuevo nombre"));
        peticionComo(nueva, get("/personas/{id}", personaId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nuevo nombre"));
        // El antiguo correo puede registrarse otra vez sin heredar la sesión anterior.
        registrarCuenta("Otra cuenta", EMAIL_A, PASSWORD);
        peticionComo(otraSesion, get("/personas")).andExpect(status().isUnauthorized());
    }

    @Test
    void rechazarEdicionConCorreoOcupado() throws Exception {
        crearSegundoUsuario();
        peticion(put("/cuenta/perfil").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Otro","email":"%s","passwordActual":"%s"}
                        """.formatted(EMAIL_B, PASSWORD)))
                .andExpect(status().isConflict());
        peticion(get("/auth/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_A));
    }

    @Test
    void rechazarCambioDePasswordSinPasswordActualCorrecta() throws Exception {
        peticion(put("/cuenta/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"passwordActual":"incorrecta","passwordNueva":"Nueva123456"}
                        """))
                .andExpect(status().isBadRequest());
        assertTrue(passwordEncoder.matches(PASSWORD, usuario(EMAIL_A).getPassword()));
    }

    @Test
    void cambiarPasswordEInvalidarOtrasSesiones() throws Exception {
        SesionPrueba otraSesion = iniciarSesion(EMAIL_A, PASSWORD);
        String nueva = "Nueva123456";
        peticion(put("/cuenta/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"passwordActual":"%s","passwordNueva":"%s"}
                        """.formatted(PASSWORD, nueva)))
                .andExpect(status().isNoContent());
        peticionComo(otraSesion, get("/auth/me")).andExpect(status().isUnauthorized());
        assertTrue(passwordEncoder.matches(nueva, usuario(EMAIL_A).getPassword()));
        assertFalse(passwordEncoder.matches(PASSWORD, usuario(EMAIL_A).getPassword()));
        peticionComo(iniciarSesion(EMAIL_A, nueva), get("/auth/me")).andExpect(status().isOk());
    }

    private String cuerpoReparto(Long pagador, String importe, Long... participantes) {
        String ids = java.util.Arrays.stream(participantes).map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        return """
                {"concepto":"Cena","pagadorId":%d,"importe":%s,"participantes":[%s]}
                """.formatted(pagador, importe, ids);
    }

    @Test
    void repartirGastoExactamenteAlCentimo() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long persona1 = crearPersona("María");
        Long persona2 = crearPersona("Pablo");
        peticion(post("/deudas/dividir").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoReparto(propia, "100.00", persona2, propia, persona1)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].importe").value(33.33))
                .andExpect(jsonPath("$[1].importe").value(33.33));
        comprobarSaldo("/deudas/total-que-me-deben", propia, "66.66");
    }

    @Test
    void repartirGastoSinIncluirAlPagador() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long persona1 = crearPersona("María");
        Long persona2 = crearPersona("Pablo");
        peticion(post("/deudas/dividir").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoReparto(propia, "0.03", persona2, persona1)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(2));
        comprobarSaldo("/deudas/total-que-me-deben", propia, "0.03");
    }

    @Test
    void rechazarRepartoConPersonaAjenaSinCrearDeudas() throws Exception {
        crearSegundoUsuario();
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long ajena = usuario(EMAIL_B).getPersonaPropiaId();
        Long persona1 = crearPersona("María");
        peticion(post("/deudas/dividir").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoReparto(propia, "100.00", persona1, ajena)))
                .andExpect(status().isNotFound());
        peticion(get("/deudas")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rechazarRepartosInvalidos() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long contacto = crearPersona("María");
        for (String cuerpo : new String[]{
                cuerpoReparto(propia, "100.00", contacto, contacto),
                cuerpoReparto(propia, "0.01", propia, contacto),
                cuerpoReparto(propia, "10.123", propia, contacto),
                cuerpoReparto(propia, "100.00", contacto)}) {
            peticion(post("/deudas/dividir").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        peticion(get("/deudas")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    private Long solicitarAmistad(SesionPrueba segunda) throws Exception {
        peticion(post("/amistades").contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"email":"%s"}
                        """.formatted(EMAIL_B))).andExpect(status().isNoContent());
        verify(correoService).enviarAmistad(EMAIL_B, "Usuario A");
        String json = peticionComo(segunda, get("/amistades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].direccion").value("RECIBIDA"))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(json, "$[0].id");
        return id.longValue();
    }

    private Long contactoAmigo(SesionPrueba sesion) throws Exception {
        String json = peticionComo(sesion, get("/amistades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("ACEPTADA"))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(json, "$[0].personaId");
        return id.longValue();
    }

    @Test
    void aceptarAmistadCreaContactosReciprocos() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticion(get("/personas")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        peticion(post("/amistades/{id}/aceptar", amistad)).andExpect(status().isConflict());
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long contactoA = contactoAmigo(sesionActual);
        Long contactoB = contactoAmigo(segunda);
        assertNotEquals(contactoA, contactoB);
        peticion(get("/personas/{id}", contactoA)).andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Usuario B"));
        peticionComo(segunda, get("/personas/{id}", contactoB)).andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Usuario A"));
        peticionComo(segunda, get("/personas/{id}", contactoA)).andExpect(status().isNotFound());
    }

    @Test
    void deudaCompartidaUnicaYCompensacionAutomatica() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long contactoA = contactoAmigo(sesionActual);
        Long contactoB = contactoAmigo(segunda);
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        Long deuda12 = crearDeuda(propiaA, contactoA, "12");
        peticionComo(segunda, get("/deudas/{id}", deuda12)).andExpect(status().isOk())
                .andExpect(jsonPath("$.personaAcreedoraId").value(propiaB.intValue()))
                .andExpect(jsonPath("$.personaDeudoraId").value(contactoB.intValue()))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));
        comprobarSaldo("/deudas/saldo-neto", propiaA, "0");
        peticion(post("/deudas/{id}/aceptar", deuda12)).andExpect(status().isConflict());
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda12)).andExpect(status().isOk());
        Long deuda13 = crearDeuda(contactoA, propiaA, "13");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda13)).andExpect(status().isOk());
        comprobarEstadoDeuda(deuda12, "12", "12", "0", true);
        comprobarEstadoDeuda(deuda13, "13", "12", "1", false);
        comprobarSaldo("/deudas/saldo-neto", propiaA, "1");
        peticionComo(segunda, get("/deudas/saldo-neto").param("personaId", propiaB.toString()))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.matchesPattern("-1(?:\\.0+)?")));
        peticionComo(segunda, get("/deudas/{id}/pagos", deuda13)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("COMPENSACION"));
        assertEquals(2, deudaRepository.count());
        assertEquals(2, pagoRepository.count());
        assertEquals(pagoRepository.findByDeudaId(deuda12).get(0).getCompensacionId(),
                pagoRepository.findByDeudaId(deuda13).get(0).getCompensacionId());
        peticionComo(segunda, post("/deudas/{id}/pagos", deuda13).param("importe", "1"))
                .andExpect(status().isForbidden());
        registrarPago(deuda13, "1");
        peticionComo(segunda, get("/deudas/{id}", deuda13)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pagada").value(true));
    }

    @Test
    void revocarAmistadConservaHistorialYProtegeContactos() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long contacto = contactoAmigo(sesionActual);
        Long deuda = crearDeuda(contacto, usuario(EMAIL_A).getPersonaPropiaId(), "10");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        peticionComo(segunda, delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isOk());
        peticion(delete("/personas/{id}", contacto)).andExpect(status().isConflict());
        peticion(post("/deudas").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(contacto, usuario(EMAIL_A).getPersonaPropiaId(), "Otra", "10")))
                .andExpect(status().isConflict());
    }

    @Test
    void volverAAgregarAmigoConservaContactosDeudasYPagos() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long contactoA = contactoAmigo(sesionActual);
        Long contactoB = contactoAmigo(segunda);
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deuda = crearDeuda(contactoA, propia, "40");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        registrarPago(deuda, "15");
        peticion(delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        peticion(post("/amistades").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL_B + "\"}")).andExpect(status().isNoContent());
        peticionComo(segunda, get("/amistades")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(amistad.intValue()))
                .andExpect(jsonPath("$[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].direccion").value("RECIBIDA"));
        verify(correoService, org.mockito.Mockito.times(2)).enviarAmistad(EMAIL_B, "Usuario A");
        peticion(post("/amistades/{id}/aceptar", amistad)).andExpect(status().isConflict());
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        assertEquals(contactoA, contactoAmigo(sesionActual));
        assertEquals(contactoB, contactoAmigo(segunda));
        peticion(get("/personas")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        peticionComo(segunda, get("/personas")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        comprobarEstadoDeuda(deuda, "40", "15", "25", false);
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.importePendiente").value(25));
        assertEquals(1, deudaRepository.count());
        assertEquals(1, pagoRepository.count());
    }

    @Test
    void cancelarNuevaSolicitudDeAntiguoAmigoMantieneEsperaAntispam() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        peticionComo(segunda, delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        peticionComo(segunda, post("/amistades").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL_A + "\"}")).andExpect(status().isNoContent());
        peticion(get("/amistades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].direccion").value("RECIBIDA"));
        peticion(delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        // Repetir DELETE no convierte una invitación cancelada en una amistad revocada.
        peticion(delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        peticionComo(segunda, post("/amistades").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL_A + "\"}")).andExpect(status().isNoContent());
        peticion(get("/amistades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("CANCELADA"));
        verify(correoService).enviarAmistad(EMAIL_A, "Usuario B");
    }

    @Test
    void registroExigeCodigoYNoPermiteReutilizarlo() throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);
        peticionComo(anonima, post("/auth/registro").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoRegistro("Usuario B", EMAIL_B, PASSWORD))).andExpect(status().isCreated());
        String codigo = codigos.get(EMAIL_B + "|verificar tu cuenta");
        assertNotNull(codigo);
        peticionComo(anonima, post("/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED).param("email", EMAIL_B).param("password", PASSWORD))
                .andExpect(status().isUnauthorized());
        String cuerpo = """ 
                {"email":"%s","codigo":"%s"}
                """.formatted(EMAIL_B, codigo);
        String incorrecto = codigo.equals("000000") ? "111111" : "000000";
        peticionComo(anonima, post("/auth/verificar").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo.replace(codigo, incorrecto))).andExpect(status().isBadRequest());
        peticionComo(anonima, post("/auth/verificar").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isNoContent());
        peticionComo(anonima, post("/auth/verificar").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isBadRequest());
        iniciarSesion(EMAIL_B, PASSWORD);
    }

    @Test
    void recuperarPasswordInvalidaSesiones() throws Exception {
        SesionPrueba anonima = obtenerCsrf(null);
        peticionComo(anonima, post("/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s"}
                        """.formatted(EMAIL_A))).andExpect(status().isNoContent());
        String codigo = codigos.get(EMAIL_A + "|recuperar tu contraseña");
        assertNotNull(codigo);
        peticionComo(anonima, post("/auth/restablecer").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","codigo":"%s","passwordNueva":"NuevaPrueba123!"}
                        """.formatted(EMAIL_A, codigo))).andExpect(status().isNoContent());
        peticion(get("/auth/me")).andExpect(status().isUnauthorized());
        iniciarSesion(EMAIL_A, "NuevaPrueba123!");
    }

    @Test
    void corsPermiteFrontendLocalYRechazaOrigenAjeno() throws Exception {
        mockMvc.perform(options("/cuenta/perfil")
                .header("Origin", "http://127.0.0.1:5500")
                .header("Access-Control-Request-Method", "PUT")
                .header("Access-Control-Request-Headers", "Content-Type,X-CSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5500"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mockMvc.perform(options("/cuenta/perfil")
                .header("Origin", "https://otro.example.com")
                .header("Access-Control-Request-Method", "PUT"))
                .andExpect(status().isForbidden());
    }

    @Test
    void vincularContactoLocalConservaAmbosContactosYProponeTodoElHistorial() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long pedro = crearPersona("Pedro");
        Long deuda = crearDeuda(pedro, propia, "40");
        registrarPago(deuda, "15");
        Long liquidada = crearDeuda(pedro, propia, "5");
        registrarPago(liquidada, "5");
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long duplicado = contactoAmigo(sesionActual);
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", pedro.toString()))
                .andExpect(status().isOk()).andExpect(content().string("2"));
        assertEquals(duplicado, contactoAmigo(sesionActual));
        peticion(get("/personas/{id}", duplicado)).andExpect(status().isOk());
        peticion(get("/personas/{id}", pedro)).andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Pedro")).andExpect(jsonPath("$.amistadLocalId").value(amistad.intValue()));
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.importePendiente").value(25));
        peticionComo(segunda, get("/deudas/{id}", liquidada)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.importePendiente").value(0));
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", pedro.toString()))
                .andExpect(status().isOk()).andExpect(content().string("0"));
        peticion(get("/personas/{id}", pedro)).andExpect(status().isOk()).andExpect(jsonPath("$.tieneDeudas").value(true));
        peticion(delete("/personas/{id}", pedro)).andExpect(status().isConflict());
        comprobarSaldo("/deudas/saldo-neto", propia, "0");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        comprobarSaldo("/deudas/saldo-neto", propia, "25");
        peticionComo(segunda, get("/deudas/{id}/pagos", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        peticionComo(segunda, post("/deudas/{id}/aceptar", liquidada)).andExpect(status().isOk());
        peticionComo(segunda, get("/deudas/{id}/pagos", liquidada)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].importe").value(5));
        peticion(get("/personas/{id}", pedro)).andExpect(status().isOk()).andExpect(jsonPath("$.tieneDeudas").value(false));
        peticion(delete("/personas/{id}", pedro)).andExpect(status().isOk());
        peticion(get("/personas/{id}", duplicado)).andExpect(status().isOk());
        comprobarSaldo("/deudas/saldo-neto", propia, "25");
        assertEquals(2, deudaRepository.count());
        assertEquals(2, pagoRepository.count());
    }

    @Test
    void rechazarOCancelarDeudaImportadaConservaRegistroPrivado() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long pedro = crearPersona("Pedro");
        Long deuda = crearDeuda(pedro, propia, "40");
        registrarPago(deuda, "15");
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", pedro.toString())).andExpect(status().isOk());
        peticionComo(segunda, post("/deudas/{id}/rechazar", deuda)).andExpect(status().isOk());
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isNotFound());
        comprobarEstadoDeuda(deuda, "40", "15", "25", false);
        peticion(post("/amistades/deudas/{id}/compartir", deuda)).andExpect(status().isNoContent());
        peticion(delete("/deudas/{id}", deuda)).andExpect(status().isOk());
        comprobarEstadoDeuda(deuda, "40", "15", "25", false);
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isNotFound());
    }

    @Test
    void vincularContactoRechazaPersonaPropiaAjenaYAmistadPendiente() throws Exception {
        Long pedro = crearPersona("Pedro");
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", pedro.toString())).andExpect(status().isConflict());
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", usuario(EMAIL_A).getPersonaPropiaId().toString())).andExpect(status().isConflict());
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", usuario(EMAIL_B).getPersonaPropiaId().toString())).andExpect(status().isNotFound());
        peticion(get("/personas/{id}", pedro)).andExpect(status().isOk());
    }

    @Test
    void revocarAmistadRestauraDeudaImportadaPendiente() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long pedro = crearPersona("Pedro");
        Long deuda = crearDeuda(pedro, propia, "18");
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        peticion(post("/amistades/{id}/vincular-contacto", amistad).param("personaId", pedro.toString())).andExpect(status().isOk());
        peticionComo(segunda, delete("/amistades/{id}", amistad)).andExpect(status().isNoContent());
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isNotFound());
        comprobarSaldo("/deudas/saldo-neto", propia, "18");
    }

    @Test
    void cambioNombreProgramaAvisoTrasConfirmarTransaccion() throws Exception {
        peticion(put("/cuenta/perfil").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Nombre nuevo","email":"%s","passwordActual":"%s"}
                        """.formatted(EMAIL_A,PASSWORD))).andExpect(status().isNoContent());
        org.mockito.Mockito.verify(correoService, org.mockito.Mockito.never()).enviarAvisoCuenta(anyString(), anyString());
        // El test revierte la transacción: simulamos su callback posterior al commit.
        for (var callback : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) callback.afterCommit();
        verify(correoService).enviarAvisoCuenta(EMAIL_A, "modificado el nombre de usuario");
    }

    @Test
    void cambioPasswordProgramaAvisoTrasConfirmarTransaccion() throws Exception {
        peticion(put("/cuenta/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"passwordActual":"%s","passwordNueva":"NuevaPrueba123!"}
                        """.formatted(PASSWORD))).andExpect(status().isNoContent());
        org.mockito.Mockito.verify(correoService, org.mockito.Mockito.never()).enviarAvisoCuenta(anyString(), anyString());
        for (var callback : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) callback.afterCommit();
        verify(correoService).enviarAvisoCuenta(EMAIL_A, "cambiado la contraseña");
    }
    @Test
    void editarPropuestaExigeAceptarLaRevisionActualYProtegeLaAceptada() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long amigo = contactoAmigo(sesionActual);
        Long deuda = crearDeuda(amigo, propia, "20");
        peticion(put("/deudas/{id}", deuda).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(amigo, propia, "Corregida", "25")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revisionPropuesta").value(1));
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isConflict());
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda).param("revision", "1")).andExpect(status().isOk());
        comprobarEstadoDeuda(deuda, "25", "0", "25", false);
        peticion(put("/deudas/{id}", deuda).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(amigo, propia, "Otra", "30"))).andExpect(status().isConflict());
        peticion(delete("/deudas/{id}", deuda)).andExpect(status().isConflict());
    }

    @Test
    void restaurarContactoFusionadoConservaHistorial() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long anterior = contactoAmigo(sesionActual);
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deuda = crearDeuda(anterior, propia, "30");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        registrarPago(deuda, "10");
        peticion(post("/amistades/{id}/separar-contacto-anterior", amistad)).andExpect(status().isNoContent());
        Long nuevo = contactoAmigo(sesionActual);
        assertNotEquals(anterior, nuevo);
        peticion(get("/personas/{id}", anterior)).andExpect(status().isOk())
                .andExpect(jsonPath("$.amistadLocalId").value(amistad.intValue()));
        peticion(get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.personaDeudoraId").value(nuevo.intValue()));
        comprobarEstadoDeuda(deuda, "30", "10", "20", false);
        peticionComo(segunda, get("/deudas/{id}/pagos", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        peticion(post("/amistades/{id}/separar-contacto-anterior", amistad)).andExpect(status().isConflict());
    }

    @Test
    void editarDeudaAceptadaRequiereAcuerdoYConservaPagos() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long amigo = contactoAmigo(sesionActual);
        Long deuda = crearDeuda(amigo, propia, "40");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        registrarPago(deuda, "15");
        peticion(post("/deudas/{id}/solicitar-edicion", deuda).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(amigo, propia, "Corregida", "50")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipoCambio").value("EDITAR"))
                .andExpect(jsonPath("$.importe").value(40)).andExpect(jsonPath("$.revisionPropuesta").value(1));
        comprobarSaldo("/deudas/saldo-neto", propia, "25");
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", "1").param("accion", "ACEPTAR"))
                .andExpect(status().isForbidden());
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", "0").param("accion", "ACEPTAR"))
                .andExpect(status().isConflict());
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", "1").param("accion", "ACEPTAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "50", "15", "35", false);
        comprobarSaldo("/deudas/saldo-neto", propia, "35");
        peticionComo(segunda, get("/deudas/{id}/pagos", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].importe").value(15));
        peticion(post("/deudas/{id}/solicitar-eliminacion", deuda)).andExpect(status().isConflict());
    }

    @Test
    void eliminarDeudaAceptadaSinPagosRequiereConfirmacion() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deuda = crearDeuda(contactoAmigo(sesionActual), propia, "20");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        peticion(post("/deudas/{id}/solicitar-eliminacion", deuda)).andExpect(status().isOk());
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", "1").param("accion", "RECHAZAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "20", "0", "20", false);
        peticion(post("/deudas/{id}/solicitar-eliminacion", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.revisionPropuesta").value(3));
        comprobarSaldo("/deudas/saldo-neto", propia, "20");
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", "3").param("accion", "ACEPTAR"))
                .andExpect(status().isNoContent());
        peticion(get("/deudas/{id}", deuda)).andExpect(status().isNotFound());
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isNotFound());
        comprobarSaldo("/deudas/saldo-neto", propia, "0");
    }

    @Test
    void pagoNuevoImpideConfirmarEliminacionSolicitada() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deuda = crearDeuda(contactoAmigo(sesionActual), propia, "20");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        peticion(post("/deudas/{id}/solicitar-eliminacion", deuda)).andExpect(status().isOk());
        registrarPago(deuda, "5");
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", "1").param("accion", "ACEPTAR"))
                .andExpect(status().isConflict());
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", "1").param("accion", "CANCELAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "20", "5", "15", false);
    }


    @Test
    void rechazarDeudaEntreDosContactosLocales() throws Exception {
        Long maria = crearPersona("María");
        Long gabriel = crearPersona("Gabriel");
        peticion(post("/deudas").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(maria, gabriel, "Entre terceros", "40")))
                .andExpect(status().isBadRequest());
        assertEquals(0, deudaRepository.count());
    }

    @Test
    void permitirDeudasPropiasEnAmbosSentidos() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        crearDeuda(propia, maria, "30");
        crearDeuda(maria, propia, "50");
        comprobarSaldo("/deudas/total-que-debo", propia, "0");
        comprobarSaldo("/deudas/total-que-me-deben", propia, "20");
        comprobarSaldo("/deudas/saldo-neto", propia, "20");
    }

    @Test
    void rechazarEdicionQueEliminaParticipacionPropia() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        Long gabriel = crearPersona("Gabriel");
        Long deuda = crearDeuda(maria, propia, "40");
        registrarPago(deuda, "15");
        peticion(put("/deudas/{id}", deuda).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(maria, gabriel, "Entre terceros", "60")))
                .andExpect(status().isBadRequest());
        comprobarEstadoDeuda(deuda, "40", "15", "25", false);
        peticion(get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.personaAcreedoraId").value(propia.intValue()));
    }

    @Test
    void rechazarRepartoConPagadorDistintoDelUsuario() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        Long gabriel = crearPersona("Gabriel");
        peticion(post("/deudas/dividir").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoReparto(maria, "60", propia, gabriel)))
                .andExpect(status().isBadRequest());
        assertEquals(0, deudaRepository.count());
    }

    @Test
    void compensarDeudasLocalesConPagosPreviosSinDuplicarMovimientos() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        Long deuda = crearDeuda(maria, propia, "40");
        registrarPago(deuda, "15");
        Long opuesta = crearDeuda(propia, maria, "12");
        comprobarEstadoDeuda(deuda, "40", "27", "13", false);
        comprobarEstadoDeuda(opuesta, "12", "12", "0", true);
        peticion(get("/deudas/{id}/pagos", opuesta)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("COMPENSACION"));
        peticion(post("/deudas/compensar")).andExpect(status().isNoContent());
        peticion(post("/deudas/compensar")).andExpect(status().isNoContent());
        assertEquals(3, pagoRepository.count());
        assertEquals(pagoRepository.findByDeudaId(opuesta).get(0).getCompensacionId(),
                pagoRepository.findByDeudaId(deuda).stream().filter(p -> "COMPENSACION".equals(p.getTipo())).findFirst().orElseThrow().getCompensacionId());
        peticion(delete("/deudas/{id}", deuda)).andExpect(status().isConflict());
        comprobarSaldo("/deudas/total-que-debo", propia, "0");
        comprobarSaldo("/deudas/total-que-me-deben", propia, "13");
    }

    @Test
    void noCompensarEntreContactosDiferentes() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        Long gabriel = crearPersona("Gabriel");
        Long a = crearDeuda(maria, propia, "13");
        Long b = crearDeuda(propia, gabriel, "12");
        peticion(post("/deudas/compensar")).andExpect(status().isNoContent());
        comprobarEstadoDeuda(a, "13", "0", "13", false);
        comprobarEstadoDeuda(b, "12", "0", "12", false);
        assertEquals(0, pagoRepository.count());
    }

    @Test
    void reconciliarDeudasLocalesAnterioresYConservarSaldos() throws Exception {
        Long propietario = usuario(EMAIL_A).getId();
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        com.debio.model.Deuda a = new com.debio.model.Deuda(propia, maria, "Anterior A", new java.math.BigDecimal("12"));
        com.debio.model.Deuda b = new com.debio.model.Deuda(maria, propia, "Anterior B", new java.math.BigDecimal("13"));
        a.setUsuarioId(propietario); b.setUsuarioId(propietario);
        deudaRepository.saveAndFlush(a); deudaRepository.saveAndFlush(b);
        peticion(post("/deudas/compensar")).andExpect(status().isNoContent());
        comprobarEstadoDeuda(a.getId(), "12", "12", "0", true);
        comprobarEstadoDeuda(b.getId(), "13", "12", "1", false);
        comprobarSaldo("/deudas/saldo-neto", propia, "1");
    }

    @Test
    void compensarDeudaLocalAlReabrirPago() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        Long deuda = crearDeuda(maria, propia, "20");
        Long pago = registrarPago(deuda, "20");
        Long opuesta = crearDeuda(propia, maria, "12");
        peticion(delete("/deudas/{deudaId}/pagos/{pagoId}", deuda, pago)).andExpect(status().isOk());
        comprobarEstadoDeuda(deuda, "20", "12", "8", false);
        comprobarEstadoDeuda(opuesta, "12", "12", "0", true);
    }

    @Test
    void compensarDeudasCreadasPorDosAmigosSoloTrasAceptar() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propiaA = usuario(EMAIL_A).getPersonaPropiaId();
        Long propiaB = usuario(EMAIL_B).getPersonaPropiaId();
        Long deuda12 = crearDeuda(propiaA, contactoAmigo(sesionActual), "12");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda12)).andExpect(status().isOk());
        Long deuda13 = idRespuesta(peticionComo(segunda, post("/deudas").contentType(MediaType.APPLICATION_JSON)
                .content(cuerpoDeuda(propiaB, contactoAmigo(segunda), "Otra dirección", "13"))));
        peticion(post("/deudas/compensar")).andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda12, "12", "0", "12", false);
        assertEquals(0, pagoRepository.count());
        peticion(post("/deudas/{id}/aceptar", deuda13)).andExpect(status().isOk());
        comprobarEstadoDeuda(deuda12, "12", "12", "0", true);
        comprobarEstadoDeuda(deuda13, "13", "12", "1", false);
        comprobarSaldo("/deudas/total-que-debo", propiaA, "0");
        comprobarSaldo("/deudas/total-que-me-deben", propiaA, "1");
        peticionComo(segunda, post("/deudas/compensar")).andExpect(status().isNoContent());
        assertEquals(2, pagoRepository.count());
    }

    @Test
    void deudorPuedeSolicitarPagoYElAcreedorLoConfirmaUnaSolaVez() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long deuda = crearDeuda(contactoAmigo(sesionActual), propia, "40");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeRegistrarPago").value(true));
        peticionComo(segunda, post("/deudas/{id}/solicitar-pago", deuda).param("importe", "15"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipoCambio").value("PAGO"))
                .andExpect(jsonPath("$.importePropuesto").value(15))
                .andExpect(jsonPath("$.importePendiente").value(40));
        comprobarEstadoDeuda(deuda, "40", "0", "40", false);
        assertEquals(0, pagoRepository.count());
        String revision = deudaRepository.findById(deuda).orElseThrow().getRevisionPropuesta().toString();
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "ACEPTAR"))
                .andExpect(status().isForbidden());
        peticion(post("/deudas/{id}/pagos", deuda).param("importe", "15")).andExpect(status().isConflict());
        peticionComo(segunda, post("/deudas/{id}/solicitar-pago", deuda).param("importe", "15"))
                .andExpect(status().isConflict());
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "ACEPTAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "40", "15", "25", false);
        peticionComo(segunda, get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.importePendiente").value(25));
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "ACEPTAR"))
                .andExpect(status().isConflict());
        assertEquals(1, pagoRepository.count());
    }

    @Test
    void rechazarOCancelarSolicitudDePagoNoModificaSaldo() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long deuda = crearDeuda(usuario(EMAIL_A).getPersonaPropiaId(), contactoAmigo(sesionActual), "40");
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        peticion(post("/deudas/{id}/solicitar-pago", deuda).param("importe", "15")).andExpect(status().isOk());
        String revision = deudaRepository.findById(deuda).orElseThrow().getRevisionPropuesta().toString();
        peticionComo(segunda, post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "RECHAZAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "40", "0", "40", false);
        peticion(post("/deudas/{id}/solicitar-pago", deuda).param("importe", "20")).andExpect(status().isOk());
        revision = deudaRepository.findById(deuda).orElseThrow().getRevisionPropuesta().toString();
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "CANCELAR"))
                .andExpect(status().isNoContent());
        comprobarEstadoDeuda(deuda, "40", "0", "40", false);
        assertEquals(0, pagoRepository.count());
    }

    @Test
    void solicitudDePagoValidaImportesYSaldoAlConfirmar() throws Exception {
        SesionPrueba segunda = crearSegundoUsuario();
        Long amistad = solicitarAmistad(segunda);
        peticionComo(segunda, post("/amistades/{id}/aceptar", amistad)).andExpect(status().isNoContent());
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long contacto = contactoAmigo(sesionActual);
        Long deuda = crearDeuda(contacto, propia, "40");
        peticionComo(segunda, post("/deudas/{id}/solicitar-pago", deuda).param("importe", "15"))
                .andExpect(status().isConflict());
        peticionComo(segunda, post("/deudas/{id}/aceptar", deuda)).andExpect(status().isOk());
        for (String importe : new String[]{"0", "-1", "40.01", "1.001"}) {
            peticionComo(segunda, post("/deudas/{id}/solicitar-pago", deuda).param("importe", importe))
                    .andExpect(status().isBadRequest());
        }
        peticion(post("/deudas/{id}/solicitar-pago", deuda).param("importe", "10")).andExpect(status().isForbidden());
        peticionComo(segunda, post("/deudas/{id}/solicitar-pago", deuda).param("importe", "30")).andExpect(status().isOk());
        String revision = deudaRepository.findById(deuda).orElseThrow().getRevisionPropuesta().toString();
        Long opuesta = crearDeuda(propia, contacto, "20");
        peticionComo(segunda, post("/deudas/{id}/aceptar", opuesta)).andExpect(status().isOk());
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "ACEPTAR"))
                .andExpect(status().isConflict());
        comprobarEstadoDeuda(deuda, "40", "20", "20", false);
        assertEquals(2, pagoRepository.count());
        peticion(post("/deudas/{id}/responder-cambio", deuda).param("revision", revision).param("accion", "RECHAZAR"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deudaYPagoGuardanFechaHoraYLaConservanAlEditar() throws Exception {
        java.time.Instant inicio = java.time.Instant.now().minusSeconds(1);
        Long deuda = crearDeuda("40");
        Long pago = registrarPago(deuda, "15");
        deudaRepository.flush();
        pagoRepository.flush();
        java.time.Instant creacion = deudaRepository.findById(deuda).orElseThrow().getFechaCreacion();
        java.time.Instant fechaHora = pagoRepository.findById(pago).orElseThrow().getFechaHora();
        assertNotNull(creacion);
        assertNotNull(fechaHora);
        assertFalse(creacion.isBefore(inicio));
        assertFalse(fechaHora.isBefore(creacion));
        assertFalse(fechaHora.isAfter(java.time.Instant.now().plusSeconds(1)));
        peticion(get("/deudas/{id}", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaCreacion").isString());
        peticion(get("/deudas/{id}/pagos", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fechaHora").isString());
        peticion(put("/deudas/{id}/pagos/{pagoId}", deuda, pago).param("importe", "20"))
                .andExpect(status().isOk());
        assertEquals(fechaHora, pagoRepository.findById(pago).orElseThrow().getFechaHora());
        assertEquals(creacion, deudaRepository.findById(deuda).orElseThrow().getFechaCreacion());
    }

    @Test
    void pagoAntiguoConservaFechaSinInventarHora() throws Exception {
        Long deuda = crearDeuda("40");
        com.debio.model.Pago antiguo = new com.debio.model.Pago();
        antiguo.setDeudaId(deuda);
        antiguo.setImporte(new java.math.BigDecimal("15"));
        antiguo.setFecha(java.time.LocalDate.of(2026, 11, 30));
        pagoRepository.saveAndFlush(antiguo);
        peticion(get("/deudas/{id}/pagos", deuda)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fecha").value("2026-11-30"))
                .andExpect(jsonPath("$[0].fechaHora").doesNotExist());
    }

    @Test
    void movimientosDeUnaCompensacionGuardanLaMismaFechaHora() throws Exception {
        Long propia = usuario(EMAIL_A).getPersonaPropiaId();
        Long maria = crearPersona("María");
        crearDeuda(maria, propia, "13");
        crearDeuda(propia, maria, "12");
        pagoRepository.flush();
        var movimientos = pagoRepository.findAll();
        assertEquals(2, movimientos.size());
        assertNotNull(movimientos.get(0).getFechaHora());
        assertEquals(movimientos.get(0).getFechaHora(), movimientos.get(1).getFechaHora());
        assertEquals(movimientos.get(0).getCompensacionId(), movimientos.get(1).getCompensacionId());
    }
}
