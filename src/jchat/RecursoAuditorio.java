package jchat;

/**
 * RECURSO AUDITORIO - Recursos R2 (capacidad) y R3 (equipamiento)
 *
 * Wrapper que delega al GestorSincronizacion para operaciones
 * sobre semáforos de capacidad y equipamiento.
 *
 * Los semáforos reales viven en GestorSincronizacion.
 * Esta clase provee una interfaz semántica más clara para
 * los hilos que la usan.
 */
public class RecursoAuditorio {

    private final GestorSincronizacion gestor;

    // ── Constructor ───────────────────────────────────────────────
    public RecursoAuditorio(GestorSincronizacion gestor) {
        this.gestor = gestor;
    }

    // ── Capacidad (R2) ────────────────────────────────────────────

    /**
     * Verifica si hay capacidad disponible para N asistentes.
     * Solo lectura — no bloquea el semáforo.
     */
    public boolean hayCapacidad(int asistentes) {
        return gestor.capacidadDisponible() >= asistentes;
    }

    /**
     * Libera N unidades de capacidad (cancelación o expiración).
     */
    public void liberarCapacidad(int asistentes) {
        gestor.getSemCapacidad().release(asistentes);
    }

    // ── Equipamiento (R3) ─────────────────────────────────────────

    /**
     * Verifica si el equipo solicitado está disponible.
     * Solo lectura — no bloquea semáforos.
     */
    public boolean hayEquipo(Reserva.Equipo equipo) {
        return switch (equipo) {
            case PROYECTOR -> gestor.proyectoresDisponibles() > 0;
            case MICROFONO -> gestor.microfonosDisponibles() > 0;
            case SONIDO    -> gestor.sonidosDisponibles() > 0;
            case COMPLETO  -> gestor.proyectoresDisponibles() > 0
                           && gestor.microfonosDisponibles() > 0
                           && gestor.sonidosDisponibles() > 0;
            case NINGUNO   -> true;
        };
    }

    /**
     * Libera el equipamiento de una reserva cancelada o expirada.
     * Delega a GestorSincronizacion.
     */
    public void liberarEquipo(Reserva.Equipo equipo) {
        gestor.liberarDeReserva(0, equipo); // 0 asistentes = solo libera equipo
    }

    // ── Consultas de estado ───────────────────────────────────────

    public int capacidadDisponible()   { return gestor.capacidadDisponible(); }
    public int proyectoresDisponibles(){ return gestor.proyectoresDisponibles(); }
    public int microfonosDisponibles() { return gestor.microfonosDisponibles(); }
    public int sonidosDisponibles()    { return gestor.sonidosDisponibles(); }

    @Override
    public String toString() {
        return String.format(
            "Capacidad libre: %d | Proyectores: %d | Micrófonos: %d | Sonido: %d",
            capacidadDisponible(),
            proyectoresDisponibles(),
            microfonosDisponibles(),
            sonidosDisponibles()
        );
    }
}