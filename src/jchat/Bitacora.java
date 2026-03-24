package jchat;

/**
 * BITACORA - Recurso compartido R5 (registro de eventos del sistema)
 *
 * Registra cronológicamente todos los eventos del sistema de forma
 * thread-safe. Usa el mutex_bitacora del GestorSincronizacion (Nivel 5)
 * para serializar escrituras concurrentes y evitar RC-4.
 *
 * Reutiliza Files.java del proyecto para persistencia en disco.
 *
 * Tipos de eventos registrados:
 *   RESERVA_TEMPORAL  → Nueva reserva temporal creada
 *   CONFIRMACION      → Reserva confirmada
 *   CANCELACION       → Reserva cancelada por usuario
 *   EXPIRACION_TTL    → Reserva expirada por tiempo
 *   CONEXION          → Cliente conectado
 *   DESCONEXION       → Cliente desconectado
 *   ERROR             → Error del sistema
 */

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class Bitacora {

    // ── Tipos de evento ───────────────────────────────────────────
    public enum TipoEvento {
        RESERVA_TEMPORAL,
        CONFIRMACION,
        CANCELACION,
        EXPIRACION_TTL,
        CONEXION,
        DESCONEXION,
        ERROR,
        SISTEMA
    }

    // ── Atributos ─────────────────────────────────────────────────
    private final GestorSincronizacion gestor;
    private final List<String> entradasEnMemoria = new ArrayList<>();
    private final String archivoLog = "bitacora_auditorio.txt";
    private final SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");

    // ── Constructor ───────────────────────────────────────────────
    public Bitacora(GestorSincronizacion gestor) {
        this.gestor = gestor;
        // Entrada inicial del sistema
        registrar(TipoEvento.SISTEMA, "SISTEMA", "Bitácora inicializada");
    }

    // ── Registrar evento (SC-07) ──────────────────────────────────
    /**
     * Registra un evento en memoria y en disco.
     * Usa mutex_bitacora (Nivel 5) — exclusión mutua total.
     * Previene RC-4 (corrupción por escritura simultánea).
     */
    public void registrar(TipoEvento tipo, String actor, String descripcion) {
        String entrada = formatearEntrada(tipo, actor, descripcion);

        gestor.getMutexBitacora().lock();
        try {
            // Guardar en memoria
            entradasEnMemoria.add(entrada);

            // Persistir en disco
            escribirEnDisco(entrada);

            // Mostrar en consola del servidor
            System.out.println("[BITACORA] " + entrada);

        } finally {
            gestor.getMutexBitacora().unlock();
        }
    }

    // ── Métodos de conveniencia por tipo de evento ────────────────

    public void registrarConexion(String usuario, String rol) {
        registrar(TipoEvento.CONEXION, usuario,
                "Conectado con rol: " + rol);
    }

    public void registrarDesconexion(String usuario) {
        registrar(TipoEvento.DESCONEXION, usuario, "Desconectado del sistema");
    }

    public void registrarReservaTemporal(Reserva reserva) {
        registrar(TipoEvento.RESERVA_TEMPORAL, reserva.getSolicitante(),
                String.format("Reserva temporal %s | %s %s | %d personas | %s | TTL: %ds",
                        reserva.getId(), reserva.getFecha(), reserva.getHora(),
                        reserva.getAsistentes(), reserva.getEquipo(),
                        reserva.segundosRestantes()));
    }

    public void registrarConfirmacion(Reserva reserva) {
        registrar(TipoEvento.CONFIRMACION, reserva.getSolicitante(),
                String.format("Reserva %s confirmada | %s %s",
                        reserva.getId(), reserva.getFecha(), reserva.getHora()));
    }

    public void registrarCancelacion(Reserva reserva, String motivo) {
        registrar(TipoEvento.CANCELACION, reserva.getSolicitante(),
                String.format("Reserva %s cancelada | Motivo: %s",
                        reserva.getId(), motivo));
    }

    public void registrarExpiracion(Reserva reserva) {
        registrar(TipoEvento.EXPIRACION_TTL, "SISTEMA",
                String.format("Reserva %s expirada por TTL | %s %s | %s",
                        reserva.getId(), reserva.getFecha(),
                        reserva.getHora(), reserva.getSolicitante()));
    }

    public void registrarError(String actor, String descripcion) {
        registrar(TipoEvento.ERROR, actor, "ERROR: " + descripcion);
    }

    // ── Consultar bitácora en memoria (con lock de lectura) ───────
    /**
     * Retorna todas las entradas en memoria.
     * También usa mutex_bitacora para consistencia.
     */
    public List<String> getEntradas() {
        gestor.getMutexBitacora().lock();
        try {
            return new ArrayList<>(entradasEnMemoria);
        } finally {
            gestor.getMutexBitacora().unlock();
        }
    }

    /**
     * Retorna las últimas N entradas.
     */
    public List<String> getUltimasEntradas(int n) {
        gestor.getMutexBitacora().lock();
        try {
            int total = entradasEnMemoria.size();
            int desde = Math.max(0, total - n);
            return new ArrayList<>(entradasEnMemoria.subList(desde, total));
        } finally {
            gestor.getMutexBitacora().unlock();
        }
    }

    // ── Formato de entrada ────────────────────────────────────────
    private String formatearEntrada(TipoEvento tipo, String actor,
                                     String descripcion) {
        String timestamp = sdf.format(new Date());
        return String.format("[%s] [%-16s] [%-20s] %s",
                timestamp, tipo, actor, descripcion);
    }

    // ── Escritura en disco (reutiliza lógica de Files.java) ───────
    private void escribirEnDisco(String entrada) {
        try {
            // append=true para no sobreescribir entradas anteriores
            FileWriter fw = new FileWriter(archivoLog, true);
            PrintWriter pw = new PrintWriter(fw);
            pw.println(entrada);
            pw.close();
        } catch (IOException e) {
            System.out.println("[ERROR] Bitacora no pudo escribir: "
                    + e.getMessage());
        }
    }

    // ── Limpiar bitácora (solo para pruebas) ──────────────────────
    public void limpiar() {
        gestor.getMutexBitacora().lock();
        try {
            entradasEnMemoria.clear();
        } finally {
            gestor.getMutexBitacora().unlock();
        }
    }

    @Override
    public String toString() {
        return "Bitacora{entradas=" + entradasEnMemoria.size() + "}";
    }
}