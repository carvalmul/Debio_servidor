
package com.debio.gestor;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DebioApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    // ==================================================
    // MÉTODOS AUXILIARES
    // ==================================================

    private Long crearPersona(String nombre) throws Exception {

        String respuesta = mockMvc.perform(post("/personas")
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

        String respuesta = mockMvc.perform(post("/deudas")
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

        String respuesta = mockMvc.perform(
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

        String respuesta = mockMvc.perform(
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

        String respuesta = mockMvc.perform(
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

        mockMvc.perform(get("/personas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void obtenerPersonaPorId() throws Exception {

        Long id = crearPersona("Alejandro");

        mockMvc.perform(get("/personas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Alejandro"));
    }

    @Test
    void obtenerPersonaInexistente() throws Exception {

        mockMvc.perform(get("/personas/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound());
    }

    @Test
    void actualizarPersonaCorrectamente() throws Exception {

        Long id = crearPersona("Alejandro");

        mockMvc.perform(put("/personas/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "nombre": "Alex"
                        }
                        """))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/personas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Alex"));
    }

    @Test
    void eliminarPersonaCorrectamente() throws Exception {

        Long id = crearPersona("Alejandro");

        mockMvc.perform(delete("/personas/{id}", id))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/personas/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarPersonaConNombreVacio() throws Exception {

        mockMvc.perform(post("/personas")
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

        mockMvc.perform(post("/personas")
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

        mockMvc.perform(delete("/personas/{id}", deudor))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/personas/{id}", acreedor))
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

        mockMvc.perform(get("/deudas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void obtenerDeudaInexistente() throws Exception {

        mockMvc.perform(get("/deudas/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarDeudaConPersonaInexistente() throws Exception {

        Long deudor = crearPersona("Alejandro");

        mockMvc.perform(post("/deudas")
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

        mockMvc.perform(post("/deudas")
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

        mockMvc.perform(post("/deudas")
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

        mockMvc.perform(put("/deudas/{id}", deudaId)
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

        mockMvc.perform(delete("/deudas/{id}", deudaId))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/deudas/{id}", deudaId))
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

            mockMvc.perform(post("/deudas")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpoDeuda(
                            deudor,
                            acreedor,
                            "Prueba",
                            importe
                    )))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(get("/deudas"))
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

        String respuesta = mockMvc.perform(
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

        mockMvc.perform(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void registrarPagoEnDeudaInexistente() throws Exception {

        mockMvc.perform(
                post("/deudas/{deudaId}/pagos", Long.MAX_VALUE)
                        .param("importe", "10.00"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazarPagoSuperiorAlPendiente() throws Exception {

        Long deudaId = crearDeuda("0.30");

        registrarPago(deudaId, "0.10");

        mockMvc.perform(
                post("/deudas/{deudaId}/pagos", deudaId)
                        .param("importe", "0.21"))
                .andExpect(status().isBadRequest());

        comprobarEstadoDeuda(
                deudaId, "0.30", "0.10", "0.20", false);

        mockMvc.perform(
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

            mockMvc.perform(
                    post("/deudas/{deudaId}/pagos", deudaId)
                            .param("importe", importe))
                    .andExpect(status().isBadRequest());
        }

        comprobarEstadoDeuda(
                deudaId, "100.00", "0", "100.00", false);

        mockMvc.perform(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rechazarPagoSinImporte() throws Exception {

        Long deudaId = crearDeuda("100.00");

        mockMvc.perform(
                post("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isBadRequest());
    }

    @Test
    void actualizarPagoCorrectamente() throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "30.00");

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(
                post("/deudas/{deudaId}/pagos", deudaId)
                        .param("importe", "0.01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reabrirDeudaAlModificarPago() throws Exception {

        Long deudaId = crearDeuda("100.00");

        Long pagoId = registrarPago(deudaId, "100.00");

        mockMvc.perform(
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

        mockMvc.perform(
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

        mockMvc.perform(put("/deudas/{id}", deudaId)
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

        mockMvc.perform(put("/deudas/{id}", deudaId)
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

        mockMvc.perform(put("/deudas/{id}", deudaId)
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

        mockMvc.perform(get("/deudas/saldo-neto")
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

        mockMvc.perform(delete("/deudas/{id}", deudaId))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/deudas/{id}", deudaId))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                get("/deudas/{deudaId}/pagos", deudaId))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                put("/deudas/{deudaId}/pagos/{pagoId}",
                        deudaId, pagoId)
                        .param("importe", "10.00"))
                .andExpect(status().isNotFound());
    }
}
