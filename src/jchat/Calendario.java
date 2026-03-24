package jchat;

import java.util.HashMap;
import java.util.Map;

/**
 * CALENDARIO - Recurso compartido R1 (el más contendido)
 *
 * Estructura indexada por "fecha-hora" que almacena el estado
 * de cada franja horaria del auditorio.
 *
 * Usa el RWLock del GestorSincronizacion (Nivel 1):
 *   - Múltiples lectores simultáneos (consultas de disponibilidad)
 *   - Escritor exclusivo (reservar, confirmar, cancelar)
 *
 * Métodos "SinLock": deben llamarse con el writeLock ya adquirido
 * desde HiloReserva o HiloTTL (para respetar el orden jerárquico).
 */
public class Calendario {

    private final GestorSincronizacion gestor;

    // Mapa principal: clave = "fecha-hora", valor = Reserva activa
    private final Map<String, Reserva> franjas = new HashMap<>();

    // ── Constructor ───────────────────────────────────────────────
    public Calendario(GestorSincronizacion gestor) {
        this.gestor = gestor;
    }

    // ── Clave interna ─────────────────────────────────────────────
    private String clave(String fecha, String hora) {
        return fecha + "-" + hora;
    }

    // ── Consulta con readLock (SC-01) ─────────────────────────────
    /**
     * Verifica si una franja está disponible.
     * Usa readLock — permite múltiples lectores simultáneos.
     */
    public boolean estaDisponible(String fecha, String hora) {
        gestor.lockLecturaCalendario().lock();
        try {
            return !franjas.containsKey(clave(fecha, hora));
        } finally {
            gestor.lockLecturaCalendario().unlock();
        }
    }

    /**
     * Versión sin lock — llamar solo con writeLock ya adquirido.
     * Usada en HiloReserva.procesarReserva() para verificar y
     * marcar en la misma sección crítica (evita RC-1).
     */
    public boolean estaDisponibleSinLock(String fecha, String hora) {
        return !franjas.containsKey(clave(fecha, hora));
    }

    // ── Marcar temporal (SC-02) ───────────────────────────────────
    /**
     * Marca una franja como RESERVADO_TEMPORAL.
     * Sin lock — debe llamarse con writeLock adquirido externamente.
     */
    public void marcarTemporalSinLock(String fecha, String hora, Reserva reserva) {
        franjas.put(clave(fecha, hora), reserva);
    }

    // ── Confirmar reserva (SC-03) ─────────────────────────────────
    /**
     * Cambia estado de TEMPORAL → CONFIRMADA en el mapa.
     * Sin lock — debe llamarse con writeLock adquirido externamente.
     */
    public void confirmarReservaSinLock(Reserva reserva) {
        String clave = clave(reserva.getFecha(), reserva.getHora());
        if (franjas.containsKey(clave)) {
            // La reserva ya está en el mapa, solo actualizamos su estado
            // (el estado se actualiza en el objeto Reserva directamente)
            franjas.put(clave, reserva);
        }
    }

    // ── Liberar franja (SC-04 y SC-08) ───────────────────────────
    /**
     * Elimina la franja del mapa (cancelación o expiración TTL).
     * Adquiere writeLock propio — usado por HiloTTL.
     */
    public void liberarFranja(Reserva reserva) {
        gestor.lockEscrituraCalendario().lock();
        try {
            franjas.remove(clave(reserva.getFecha(), reserva.getHora()));
        } finally {
            gestor.lockEscrituraCalendario().unlock();
        }
    }

    // ── Buscar por ID (SC-09) ─────────────────────────────────────
    /**
     * Busca una reserva por su ID en todo el calendario.
     * Usa readLock.
     */
    public Reserva buscarReservaPorId(String idReserva) {
        gestor.lockLecturaCalendario().lock();
        try {
            for (Reserva r : franjas.values()) {
                if (r.getId().equals(idReserva)) return r;
            }
            return null;
        } finally {
            gestor.lockLecturaCalendario().unlock();
        }
    }

    // ── Estado general (SC-09) ────────────────────────────────────
    public int totalReservas() {
        gestor.lockLecturaCalendario().lock();
        try {
            return franjas.size();
        } finally {
            gestor.lockLecturaCalendario().unlock();
        }
    }

    @Override
    public String toString() {
        return "Calendario{franjas=" + franjas.size() + "}";
    }
    // ── Obtener todas las reservas (para la vista del admin) ──────
public java.util.List<Reserva> getTodasLasReservas() {
    gestor.lockLecturaCalendario().lock();
    try {
        return new java.util.ArrayList<>(franjas.values());
    } finally {
        gestor.lockLecturaCalendario().unlock();
    }
}
}