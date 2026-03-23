package jchat;

import java.util.List;

/**
 * HILO TTL - Expiración automática de reservas temporales
 *
 * Hilo demonio que corre indefinidamente en el servidor.
 * Cada INTERVALO_MS milisegundos revisa la ColaTTL y expira
 * las reservas TEMPORALES que hayan superado su tiempo de vida.
 *
 * Orden jerárquico (SC-08):
 *   R1 (Calendario) → R3 (RecursoAuditorio) → R4 (ColaTTL) → R5 (Bitácora)
 */
public class HiloTTL extends Thread {

    private static final long INTERVALO_MS = 5_000;

    private final Calendario           calendario;
    private final RecursoAuditorio     recursos;
    private final ColaTTL              colaTTL;
    private final Bitacora             bitacora;
    private final GestorSincronizacion gestor;

    // ── Constructor ───────────────────────────────────────────────
    public HiloTTL(Calendario calendario, RecursoAuditorio recursos,
                   ColaTTL colaTTL, Bitacora bitacora,
                   GestorSincronizacion gestor) {
        this.calendario = calendario;
        this.recursos   = recursos;
        this.colaTTL    = colaTTL;
        this.bitacora   = bitacora;
        this.gestor     = gestor;
        setName("HiloTTL");
    }

    // ── Ciclo principal ───────────────────────────────────────────
    @Override
    public void run() {
        bitacora.registrar(Bitacora.TipoEvento.SISTEMA, "HiloTTL",
            "Hilo de expiración iniciado (intervalo: " + INTERVALO_MS / 1000 + "s)");

        while (!Thread.currentThread().isInterrupted()) {
            try {
                Thread.sleep(INTERVALO_MS);
                procesarExpiraciones();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                bitacora.registrar(Bitacora.TipoEvento.SISTEMA, "HiloTTL",
                    "Hilo de expiración interrumpido");
                break;
            }
        }
    }

    // ── Lógica de expiración ──────────────────────────────────────
    private void procesarExpiraciones() {
        List<Reserva> vencidas = colaTTL.obtenerVencidas();
        if (vencidas.isEmpty()) return;

        System.out.println("[TTL] Procesando " + vencidas.size() + " reserva(s) vencida(s)");
        for (Reserva reserva : vencidas) {
            expirarReserva(reserva);
        }
    }

    /**
     * Expira una reserva siguiendo el orden jerárquico estricto.
     * R1 → R3 → R4 → R5
     */
    private void expirarReserva(Reserva reserva) {
        // R1 — Liberar franja en el calendario (writeLock interno)
        calendario.liberarFranja(reserva);

        // R3 — Devolver capacidad y equipamiento
        gestor.liberarDeReserva(reserva.getAsistentes(), reserva.getEquipo());

        // R4 — Eliminar de la cola TTL (mutex_ttl interno)
        colaTTL.eliminar(reserva);

        // Marcar la reserva como expirada
        reserva.expirar();

        // R5 — Registrar en bitácora (siempre último)
        bitacora.registrarExpiracion(reserva);

        System.out.println("[TTL] Expirada: " + reserva.getId() +
            " de " + reserva.getSolicitante());
    }
}