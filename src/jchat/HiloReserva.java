package jchat;

import java.io.*;
import java.net.*;

/**
 * HILO RESERVA - Un hilo por cliente conectado
 *
 * Maneja el ciclo completo de comunicación con un cliente:
 * consulta → reserva temporal → confirmación / cancelación
 *
 * Orden jerárquico en operaciones de escritura (SC-02, SC-03, SC-04):
 *   R1 (Calendario) → R2 (Capacidad) → R3 (Equipamiento) → R4 (ColaTTL) → R5 (Bitácora)
 */
public class HiloReserva extends Thread {

    private final Socket               socket;
    private final String               idCliente;
    private final Calendario           calendario;
    private final RecursoAuditorio     recursos;
    private final ColaTTL              colaTTL;
    private final Bitacora             bitacora;
    private final GestorSincronizacion gestor;

    DataInputStream  flujoLectura;
    DataOutputStream flujoEscritura;

    // ── Constructor ───────────────────────────────────────────────
    public HiloReserva(Socket socket, String idCliente,
                       Calendario calendario, RecursoAuditorio recursos,
                       ColaTTL colaTTL, Bitacora bitacora,
                       GestorSincronizacion gestor) {
        this.socket     = socket;
        this.idCliente  = idCliente;
        this.calendario = calendario;
        this.recursos   = recursos;
        this.colaTTL    = colaTTL;
        this.bitacora   = bitacora;
        this.gestor     = gestor;
        try {
            flujoLectura  = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            flujoEscritura = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        } catch (IOException e) {
            System.out.println("[ERROR] HiloReserva constructor: " + e.getMessage());
        }
    }

    // ── Ciclo principal ───────────────────────────────────────────
    @Override
    public void run() {
        bitacora.registrarConexion(idCliente, "CLIENTE");
        responder("OK|CONECTADO");

        while (true) {
            try {
                String mensaje = flujoLectura.readUTF().trim();
                if (mensaje.isEmpty()) continue;

                String[] partes  = mensaje.split("\\|");
                String   comando = partes[0];

                switch (comando) {
                    case "CONSULTAR" -> procesarConsulta(partes);
                    case "RESERVAR"  -> procesarReserva(partes);
                    case "CONFIRMAR" -> procesarConfirmacion(partes);
                    case "CANCELAR"  -> procesarCancelacion(partes);
                    case "ESTADO"    -> procesarEstado(partes);
                    default          -> responder("ERROR|COMANDO_DESCONOCIDO");
                }

            } catch (IOException e) {
                Servidor.clientesConectados.remove(this);
                bitacora.registrarDesconexion(idCliente);
                System.out.println("[HILO] " + idCliente + " desconectado.");
                break;
            }
        }
    }

    // ── Handlers de comandos ──────────────────────────────────────

    /**
     * CONSULTAR|fecha|hora
     * SC-01 — Solo lectura con readLock sobre R1
     */
    private void procesarConsulta(String[] p) {
        if (p.length < 3) { responder("ERROR|PARAMETROS_INSUFICIENTES"); return; }
        boolean disponible = calendario.estaDisponible(p[1], p[2]);
        responder(disponible ? "OK|DISPONIBLE" : "ERROR|FRANJA_OCUPADA");
    }

    /**
     * RESERVAR|fecha|hora|asistentes|equipo|prioridad
     * SC-02 — Orden jerárquico: R1 → R2 → R3 → R4 → R5
     */
    private void procesarReserva(String[] p) {
        if (p.length < 6) { responder("ERROR|PARAMETROS_INSUFICIENTES"); return; }

        try {
            String           fecha      = p[1];
            String           hora       = p[2];
            int              asistentes = Integer.parseInt(p[3]);
            Reserva.Equipo   equipo     = Reserva.Equipo.valueOf(p[4].toUpperCase());
            Reserva.Prioridad prioridad = Reserva.Prioridad.valueOf(p[5].toUpperCase());

            // R1 — Verificar disponibilidad (writeLock para marcar temporal)
            gestor.lockEscrituraCalendario().lock();
            try {
                if (!calendario.estaDisponibleSinLock(fecha, hora)) {
                    responder("ERROR|FRANJA_OCUPADA");
                    return;
                }

                // R2 + R3 — Adquirir capacidad y equipamiento
                gestor.adquirirParaReserva(asistentes, equipo);

                try {
                    // Crear la reserva
                    Reserva reserva = new Reserva(idCliente, fecha, hora,
                                                   asistentes, equipo, prioridad);

                    // Marcar franja en calendario
                    calendario.marcarTemporalSinLock(fecha, hora, reserva);

                    // R4 — Agregar a cola TTL (mutex_ttl interno)
                    colaTTL.agregar(reserva);

                    // R5 — Registrar en bitácora (mutex_bitacora interno)
                    bitacora.registrarReservaTemporal(reserva);

                    responder("OK|TEMPORAL|" + reserva.getId() +
                              "|TTL:" + reserva.segundosRestantes());

                } catch (Exception e) {
                    // Rollback R2 + R3 si algo falla después de adquirirlos
                    gestor.liberarDeReserva(asistentes, equipo);
                    bitacora.registrarError(idCliente, "Fallo en reserva: " + e.getMessage());
                    responder("ERROR|FALLO_INTERNO");
                }

            } finally {
                gestor.lockEscrituraCalendario().unlock(); // R1 siempre se libera
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            responder("ERROR|INTERRUMPIDO");
        } catch (IllegalArgumentException e) {
            responder("ERROR|PARAMETRO_INVALIDO");
        }
    }

    /**
     * CONFIRMAR|idReserva
     * SC-03 — R1 → R4 → R5
     */
    private void procesarConfirmacion(String[] p) {
        if (p.length < 2) { responder("ERROR|PARAMETROS_INSUFICIENTES"); return; }

        String idReserva = p[1];
        Reserva reserva  = colaTTL.buscarPorId(idReserva);

        if (reserva == null) {
            responder("ERROR|RESERVA_NO_ENCONTRADA");
            return;
        }
        if (reserva.estaExpirada()) {
            responder("ERROR|RESERVA_EXPIRADA");
            return;
        }

        // R1 — writeLock para cambiar estado en calendario
        gestor.lockEscrituraCalendario().lock();
        try {
            calendario.confirmarReservaSinLock(reserva);
            reserva.confirmar();

            // R4 — Sacar de cola TTL (ya no expira)
            colaTTL.eliminar(reserva);

            // R5 — Bitácora
            bitacora.registrarConfirmacion(reserva);

            responder("OK|CONFIRMADO|" + idReserva);

        } finally {
            gestor.lockEscrituraCalendario().unlock();
        }
    }

    /**
     * CANCELAR|idReserva
     * SC-04 — R1 → R3 → R4 → R5
     */
    private void procesarCancelacion(String[] p) {
        if (p.length < 2) { responder("ERROR|PARAMETROS_INSUFICIENTES"); return; }

        String idReserva = p[1];
        Reserva reserva  = colaTTL.buscarPorId(idReserva);

        // Buscar también en confirmadas si no está en TTL
        if (reserva == null) {
            reserva = calendario.buscarReservaPorId(idReserva);
        }
        if (reserva == null) {
            responder("ERROR|RESERVA_NO_ENCONTRADA");
            return;
        }

        // R1 — writeLock
        gestor.lockEscrituraCalendario().lock();
        try {
            calendario.liberarFranja(reserva);

            // R3 — Devolver recursos
            gestor.liberarDeReserva(reserva.getAsistentes(), reserva.getEquipo());

            // R4 — Quitar de cola TTL si estaba temporal
            colaTTL.eliminar(reserva);

            reserva.cancelar();

            // R5 — Bitácora
            bitacora.registrarCancelacion(reserva, "Cancelado por cliente");

            responder("OK|CANCELADO|" + idReserva);

        } finally {
            gestor.lockEscrituraCalendario().unlock();
        }
    }

    /**
     * ESTADO|idReserva
     * Solo lectura — R1 readLock
     */
    private void procesarEstado(String[] p) {
        if (p.length < 2) { responder("ERROR|PARAMETROS_INSUFICIENTES"); return; }

        Reserva reserva = calendario.buscarReservaPorId(p[1]);
        if (reserva == null) {
            reserva = colaTTL.buscarPorId(p[1]);
        }
        if (reserva == null) {
            responder("ERROR|RESERVA_NO_ENCONTRADA");
            return;
        }
        responder("OK|ESTADO|" + reserva.getEstado() + "|" + reserva);
    }

    // ── Envío de respuesta al cliente ─────────────────────────────
    private void responder(String mensaje) {
        try {
            synchronized (flujoEscritura) {
                flujoEscritura.writeUTF(mensaje);
                flujoEscritura.flush();
            }
        } catch (IOException e) {
            System.out.println("[ERROR] Responder a " + idCliente + ": " + e.getMessage());
        }
    }

    public String getIdCliente() { return idCliente; }
}